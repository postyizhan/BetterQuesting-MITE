package com.github.postyizhan.betterquesting.i18n;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.YieldTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.lang.model.element.Modifier;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;

/**
 * Audits production Java with the JDK parser. Run this file with Java 17 from the repository root.
 * The general scan covers dotted literals, translation calls and constant concatenation.
 * The generated families below cover the project's finite lists, enums and label helpers.
 */
final class LangKeyAudit {
    private static final Pattern KEY = Pattern.compile("[a-zA-Z0-9_-]+(?:\\.[a-zA-Z0-9_-]+)+");
    private static final Pattern OWNED = Pattern.compile(
        "(?:betterquesting|bq_standard|untitled|item|tile)\\..+|config\\.(?:name|comment)\\.betterquesting\\..+");
    private static final Set<String> MINECRAFT_KEYS = Set.of(
        "advMode.command", "container.inventory", "commands.generic.permission", "gui.back", "gui.done", "gui.no", "gui.yes");
    private static final Set<String> TRANSLATORS = Set.of("translate", "I18n.getString", "I18n.getStringParams",
        "StatCollector.translateToLocal", "StatCollector.translateToLocalFormatted",
        "ChatMessageComponent.createFromTranslationKey", "ChatMessageComponent.createFromTranslationWithSubstitutions",
        "StringUtils.translate", "translate.apply");

    private final Map<String, Source> sources = new HashMap<>();
    private final Set<String> literals = new HashSet<>();
    private final Set<String> used = new TreeSet<>();
    private final Set<String> registrationNames = new HashSet<>();

    public static void main(String[] args) throws IOException {
        System.out.print(scan(Path.of(".")).format());
    }

    static Report scan(Path root) throws IOException {
        LangKeyAudit audit = new LangKeyAudit();
        Path assets = root.resolve("src/main/resources/assets/betterquesting");
        List<Source> sources = parseSources(root.resolve("src/main/java"));
        for (Source source : sources) audit.sources.putIfAbsent(source.name(), source);
        for (Source source : sources) audit.scan(source);
        audit.scanGeneratedKeys(assets);
        audit.literals.removeAll(audit.registrationNames);
        audit.used.addAll(audit.literals);

        Map<String, String> english = new HashMap<>();
        Map<String, String> chinese = new HashMap<>();
        Set<String> conflicts = new TreeSet<>();
        for (String domain : List.of("betterquesting", "bq_standard", "questbook", "cb4bq")) {
            Path domainLang = root.resolve("src/main/resources/assets").resolve(domain).resolve("lang");
            mergeCatalog(domainLang.resolve("en_US.lang"), "en_US", domain, english, conflicts);
            mergeCatalog(domainLang.resolve("zh_CN.lang"), "zh_CN", domain, chinese, conflicts);
        }
        Set<String> catalog = new HashSet<>(english.keySet());
        catalog.addAll(chinese.keySet());
        return new Report(audit.used.size(), difference(audit.used, english.keySet()),
            difference(audit.used, chinese.keySet()), difference(catalog, audit.used), conflicts);
    }

    private static List<Source> parseSources(Path root) throws IOException {
        List<Path> javaFiles;
        try (var files = Files.walk(root)) {
            javaFiles = files.filter(Files::isRegularFile).filter(path -> path.toString().endsWith(".java"))
                .sorted().toList();
        }
        if (javaFiles.isEmpty()) throw new IOException("No Java sources under " + root);
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            var task = (JavacTask) compiler.getTask(null, files, diagnostics, List.of("-proc:none"), null,
                files.getJavaFileObjectsFromPaths(javaFiles));
            List<Source> parsed = new ArrayList<>();
            for (var unit : task.parse()) {
                String filename = Path.of(unit.getSourceFile().toUri()).getFileName().toString();
                parsed.add(new Source(filename.substring(0, filename.length() - ".java".length()), unit));
            }
            for (var diagnostic : diagnostics.getDiagnostics()) {
                if (diagnostic.getKind() == Diagnostic.Kind.ERROR) throw new IOException(diagnostic.toString());
            }
            return parsed;
        }
    }

    private void scan(Source source) {
        new TreeScanner<Void, Boolean>() {
            @Override
            public Void visitLiteral(LiteralTree node, Boolean operand) {
                if (!operand && node.getValue() instanceof String value) addLiteral(value);
                return null;
            }

            @Override
            public Void visitBinary(BinaryTree node, Boolean operand) {
                if (node.getKind() == Tree.Kind.PLUS) {
                    if (!operand) strings(source, node).forEach(LangKeyAudit.this::addLiteral);
                    // The operands can contain translation calls, even when they are fragments of a larger string.
                    return super.visitBinary(node, true);
                }
                return super.visitBinary(node, operand);
            }

            @Override
            public Void visitMethodInvocation(MethodInvocationTree node, Boolean operand) {
                String method = node.getMethodSelect().toString();
                var args = node.getArguments();
                if (!args.isEmpty()) {
                    if (TRANSLATORS.contains(method) || method.endsWith(".translate")
                        || method.endsWith(".translate().apply") || method.endsWith(".addFormatted")) {
                        strings(source, args.get(0)).forEach(LangKeyAudit.this::addUsed);
                    } else if (method.equals("setUnlocalizedName")) {
                        for (String name : strings(source, args.get(0))) registerName("item.", name, ".name");
                    } else if (method.equals("REGISTRY.registerBlock") && args.size() >= 2) {
                        for (String name : strings(source, args.get(args.size() - 1))) {
                            registerName("tile.", name, ".name");
                        }
                    }
                }
                return super.visitMethodInvocation(node, false);
            }

            @Override
            public Void visitNewClass(NewClassTree node, Boolean operand) {
                if (node.getIdentifier() != null && !node.getArguments().isEmpty()) {
                    String type = node.getIdentifier().toString();
                    if (type.equals("ConfigHotkey")) {
                        for (String name : strings(source, node.getArguments().get(0))) {
                            registerName("config.name.", name, "");
                            addUsed("config.comment." + name);
                        }
                    } else if (type.equals("CommandException") || type.equals("WrongUsageException")) {
                        strings(source, node.getArguments().get(0)).forEach(LangKeyAudit.this::addUsed);
                    }
                }
                return super.visitNewClass(node, false);
            }
        }.scan(source.unit(), false);
    }

    private void addLiteral(String value) {
        if (OWNED.matcher(value).matches() && KEY.matcher(value).matches()) literals.add(value);
    }

    private void addUsed(String key) {
        if (KEY.matcher(key).matches() && !MINECRAFT_KEYS.contains(key)) used.add(key);
    }

    private void registerName(String prefix, String name, String suffix) {
        registrationNames.add(name);
        addUsed(prefix + name + suffix);
    }

    private void scanGeneratedKeys(Path assets) throws IOException {
        // These keys come from finite sets of IDs or suffixes declared in the production sources.
        include("QuestListPanelLayout", prefixBefore("QuestListPanelLayout", "id"),
            source("QuestListPanelLayout").assigned("ALL_TAB_IDS"));
        includeEnum("IQuest", "RequirementType", prefixBefore("IQuest", "name().toLowerCase(Locale.ROOT)"), Set.of());
        includeEnum("ObservationStationScan", "Status", prefix("ObservationStationDisplay", "KEY_PREFIX"), Set.of());
        include("ObservationStationDisplay", prefix("ObservationStationDisplay", "KEY_PREFIX"),
            source("ObservationStationDisplay").arguments("appendCount", 1));
        include("QuestSearch", prefixBefore("QuestSearch", "key"), enumArguments("QuestSearch", "Filter"));
        include("QuestBookmarksPage", prefix("QuestBookmarksPage", "LANG"), enumArguments("QuestBookmarksPage", "Status"));
        include("PartyPanel", prefix("PartyPanel", "KEY"), source("PartyPanel").arguments("label", 0));
        include("PartyPanel", prefix("PartyPanel", "KEY") + prefixBefore("PartyPanel", "action.key"),
            enumArguments("PartyPanel", "InvitationAction"));
        include("QuestThemePicker", prefix("QuestThemePicker", "LABEL"), source("QuestThemePicker").assigned("actions"));
        try (var themes = Files.list(assets.resolve("themes"))) {
            String prefix = prefix("QuestThemePicker", "THEME_NAME");
            themes.filter(Files::isRegularFile).map(path -> path.getFileName().toString())
                .filter(name -> name.endsWith(".json")).forEach(name -> addUsed(prefix + name.substring(0, name.length() - 5)));
        }
        scanEditorKeys();
    }

    private void scanEditorKeys() {
        Source detail = source("QuestDetailPanel");
        String detailPrefix = prefix(detail.name(), "LANG");
        String editPrefix = prefix(detail.name(), "EDIT_LANG");
        String historyPrefix = prefix("QuestEditHistory", "LANG");
        include(detail.name(), detailPrefix, detail.assigned("label"));
        include(detail.name(), editPrefix, Stream.concat(detail.assigned("editNotice"), detail.arguments("editButton", 0)));
        includeEnum("QuestClaimSession", "State", detailPrefix, Set.of("UNKNOWN", "READY"));
        Source choice = source("RewardChoiceDialog");
        include(choice.name(), detailPrefix,
            Stream.concat(choice.returns("configurationError"), choice.assignedIn("drawMessage", "key")));
        Source editor = source("QuestEditor");
        include(editor.name(), editPrefix, Stream.of(editor.arguments("text", 0), editor.arguments("addInput", 0),
            editor.returns("textError")).flatMap(stream -> stream));
        include("QuestEditEntry", editPrefix, enumArguments("QuestEditEntry", "Kind"));
        include("QuestEditEntry", editPrefix, source("QuestEditEntry").returns("error"));
        for (VariableTree value : source("QuestEditEntry").enumValues("Kind")) {
            var args = ((NewClassTree) value.getInitializer()).getArguments();
            if (args.size() == 2 && args.get(1).getKind() == Tree.Kind.INT_LITERAL) {
                strings(source("QuestEditEntry"), args.get(0)).forEach(label -> addUsed(editPrefix + "error_" + label));
            }
        }

        Source tree = source("QuestTreeEditor");
        Source line = source("QuestLineManagement");
        String treePrefix = prefix(tree.name(), "LANG");
        String linePrefix = prefix(line.name(), "LANG");
        include(tree.name(), treePrefix, Stream.of(tree.arguments("text", 0), tree.arguments("format", 0),
            tree.assigned("notice"), tree.arguments("failure", 1), tree.returns("failure")).flatMap(stream -> stream));
        strings(tree, tree.arguments("addButtons", 2)).forEach(id ->
            addUsed((id.equals("undo") || id.equals("redo") ? historyPrefix : treePrefix) + id));
        include(tree.name(), historyPrefix, tree.arguments("historyText", 0));
        include(detail.name(), historyPrefix, detail.arguments("historyButton", 0));
        include(line.name(), linePrefix, Stream.of(line.assigned("notice"), line.arguments("failure", 1),
            line.returns("failure"), line.arguments("refresh", 1), line.arguments("form", 0), line.arguments("form", 2),
            line.arguments("detailsForm", 0), line.assigned("ids"), line.assigned("edit")).flatMap(stream -> stream));
        scanRejectionKeys(treePrefix, linePrefix);
    }

    private void scanRejectionKeys(String treePrefix, String linePrefix) {
        // Chapter requests and tree requests share the enum but use different sets of reasons.
        String reason = "result.reason().name().toLowerCase(Locale.ROOT)";
        String treeRejected = treePrefix + prefixBefore("QuestTreeEditor", reason);
        String lineRejected = linePrefix + prefixBefore("QuestLineManagement", reason);
        Set<String> lineMethods = Set.of("dispatchLine", "createLine", "setLineIcon");
        Source edit = source("QuestEditTransaction");
        for (MethodTree method : nodes(edit.unit(), MethodTree.class).toList()) {
            String prefix = lineMethods.contains(method.getName().toString()) ? lineRejected : treeRejected;
            reasons(method).forEach(suffix -> addUsed(prefix + suffix));
        }
        nodes(source("QuestEditServerWiring").unit(), MethodTree.class)
            .filter(method -> method.getName().contentEquals("editLines")).flatMap(LangKeyAudit::reasons)
            .forEach(suffix -> addUsed(lineRejected + suffix));
        addUsed(lineRejected + "stale_revision");
    }

    private static Stream<String> reasons(Tree tree) {
        return nodes(tree, MemberSelectTree.class).filter(node -> node.getExpression().toString().equals("Reason"))
            .map(node -> node.getIdentifier().toString().toLowerCase(Locale.ROOT));
    }

    private Stream<ExpressionTree> enumArguments(String type, String name) {
        return source(type).enumValues(name).stream().flatMap(value ->
            ((NewClassTree) value.getInitializer()).getArguments().stream());
    }

    private void includeEnum(String type, String name, String prefix, Set<String> excluded) {
        for (var value : source(type).enumValues(name)) {
            String constant = value.getName().toString();
            if (!excluded.contains(constant)) addUsed(prefix + constant.toLowerCase(Locale.ROOT));
        }
    }

    private Source source(String name) {
        Source source = sources.get(name);
        if (source == null) throw new IllegalStateException("Missing source for " + name);
        return source;
    }

    private String prefix(String type, String field) {
        Source source = source(type);
        return strings(source, source.field(field)).stream().findFirst()
            .orElseThrow(() -> new IllegalStateException("Could not resolve " + type + "." + field));
    }

    private String prefixBefore(String type, String suffixExpression) {
        Source source = source(type);
        var prefixes = strings(source, nodes(source.unit(), BinaryTree.class)
            .filter(node -> node.getKind() == Tree.Kind.PLUS && node.getRightOperand().toString().equals(suffixExpression))
            .map(BinaryTree::getLeftOperand)).filter(value -> value.endsWith(".")).distinct().toList();
        if (prefixes.size() != 1) {
            throw new IllegalStateException("Could not resolve prefix in " + type + " for " + suffixExpression);
        }
        return prefixes.get(0);
    }

    private void include(String type, String prefix, Stream<ExpressionTree> suffixes) {
        strings(source(type), suffixes).forEach(suffix -> addUsed(prefix + suffix));
    }

    private Stream<String> strings(Source source, Stream<? extends ExpressionTree> expressions) {
        return expressions.flatMap(expression -> strings(source, expression).stream());
    }

    private List<String> strings(Source source, ExpressionTree expression) {
        return strings(source, expression, new HashSet<>());
    }

    private List<String> strings(Source source, ExpressionTree expression, Set<ExpressionTree> resolving) {
        if (expression == null || !resolving.add(expression)) return List.of();
        try {
            return switch (expression.getKind()) {
                case STRING_LITERAL -> List.of((String) ((LiteralTree) expression).getValue());
                case PARENTHESIZED -> strings(source, ((ParenthesizedTree) expression).getExpression(), resolving);
                case IDENTIFIER, MEMBER_SELECT -> {
                    Source owner = owner(source, expression);
                    yield owner == null ? List.of() : strings(owner, owner.field(name(expression)), resolving);
                }
                case PLUS -> {
                    BinaryTree binary = (BinaryTree) expression;
                    List<String> left = strings(source, binary.getLeftOperand(), resolving);
                    List<String> right = strings(source, binary.getRightOperand(), resolving);
                    yield left.stream().flatMap(first -> right.stream().map(second -> first + second)).toList();
                }
                case CONDITIONAL_EXPRESSION -> {
                    ConditionalExpressionTree choice = (ConditionalExpressionTree) expression;
                    yield Stream.of(choice.getTrueExpression(), choice.getFalseExpression())
                        .flatMap(branch -> strings(source, branch, resolving).stream()).toList();
                }
                case SWITCH_EXPRESSION -> ((SwitchExpressionTree) expression).getCases().stream()
                    .flatMap(LangKeyAudit::switchValues).flatMap(branch -> strings(source, branch, resolving).stream()).toList();
                case METHOD_INVOCATION -> callValues(source, (MethodInvocationTree) expression, resolving);
                default -> List.of();
            };
        } finally {
            resolving.remove(expression);
        }
    }

    private List<String> callValues(Source source, MethodInvocationTree call, Set<ExpressionTree> resolving) {
        if (call.getMethodSelect().toString().equals("List.of")) {
            return call.getArguments().stream().flatMap(arg -> strings(source, arg, resolving).stream()).toList();
        }
        if (call.getMethodSelect() instanceof MemberSelectTree select) {
            String method = select.getIdentifier().toString();
            if (method.equals("getNamespace") || method.equals("getPath")) {
                ExpressionTree reference = select.getExpression();
                Source owner = owner(source, reference);
                if (owner != null && owner.field(name(reference)) instanceof NewClassTree constructor
                    && constructor.getIdentifier().toString().equals("Identifier") && constructor.getArguments().size() == 2) {
                    return strings(owner, constructor.getArguments().get(method.equals("getNamespace") ? 0 : 1), resolving);
                }
            }
        }
        return List.of();
    }

    private Source owner(Source source, ExpressionTree reference) {
        if (reference instanceof IdentifierTree) return source;
        if (reference instanceof MemberSelectTree select) {
            String receiver = select.getExpression().toString();
            return receiver.equals("this") || receiver.equals(source.name()) ? source : sources.get(receiver);
        }
        return null;
    }

    private static String name(ExpressionTree tree) {
        if (tree instanceof IdentifierTree identifier) return identifier.getName().toString();
        return ((MemberSelectTree) tree).getIdentifier().toString();
    }

    private static Stream<ExpressionTree> switchValues(CaseTree branch) {
        if (branch.getBody() instanceof ExpressionTree expression) return Stream.of(expression);
        return nodes(branch, YieldTree.class).map(YieldTree::getValue);
    }

    private static <T extends Tree> Stream<T> nodes(Tree root, Class<T> type) {
        List<T> matches = new ArrayList<>();
        new TreeScanner<Void, Void>() {
            @Override
            public Void scan(Tree node, Void unused) {
                if (type.isInstance(node)) matches.add(type.cast(node));
                return super.scan(node, unused);
            }
        }.scan(root, null);
        return matches.stream();
    }

    private record Source(String name, CompilationUnitTree unit) {
        ExpressionTree field(String name) {
            return unit.getTypeDecls().stream().filter(ClassTree.class::isInstance).map(ClassTree.class::cast)
                .flatMap(type -> type.getMembers().stream()).filter(VariableTree.class::isInstance)
                .map(VariableTree.class::cast).filter(field -> field.getName().contentEquals(name)
                    && field.getModifiers().getFlags().contains(Modifier.FINAL))
                .map(VariableTree::getInitializer).filter(Objects::nonNull).findFirst().orElse(null);
        }

        Stream<ExpressionTree> arguments(String method, int index) {
            return nodes(unit, MethodInvocationTree.class)
                .filter(call -> LangKeyAudit.name(call.getMethodSelect()).equals(method))
                .filter(call -> call.getArguments().size() > index).map(call -> call.getArguments().get(index));
        }

        Stream<ExpressionTree> assigned(String name) {
            return assigned(unit, name);
        }

        Stream<ExpressionTree> assignedIn(String method, String name) {
            return nodes(unit, MethodTree.class).filter(node -> node.getName().contentEquals(method))
                .flatMap(node -> assigned(node.getBody(), name));
        }

        private static Stream<ExpressionTree> assigned(Tree root, String name) {
            return Stream.concat(nodes(root, VariableTree.class).filter(variable -> variable.getName().contentEquals(name))
                .map(VariableTree::getInitializer), nodes(root, AssignmentTree.class)
                .filter(assignment -> assignment.getVariable().toString().equals(name)).map(AssignmentTree::getExpression));
        }

        Stream<ExpressionTree> returns(String method) {
            return nodes(unit, MethodTree.class).filter(node -> node.getName().contentEquals(method))
                .flatMap(node -> nodes(node.getBody(), ReturnTree.class)).map(ReturnTree::getExpression);
        }

        List<VariableTree> enumValues(String name) {
            ClassTree type = nodes(unit, ClassTree.class).filter(node -> node.getKind() == Tree.Kind.ENUM
                && node.getSimpleName().contentEquals(name)).findFirst().orElseThrow();
            return type.getMembers().stream().filter(VariableTree.class::isInstance).map(VariableTree.class::cast)
                .filter(value -> value.getType().toString().equals(name) && value.getInitializer() instanceof NewClassTree)
                .toList();
        }
    }

    private static void mergeCatalog(Path file, String locale, String domain, Map<String, String> target,
        Set<String> conflicts) throws IOException {
        if (!Files.isRegularFile(file)) return;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            int separator = line.indexOf('=');
            if (!line.isBlank() && !line.startsWith("#") && separator > 0) {
                String key = line.substring(0, separator);
                String value = line.substring(separator + 1);
                String previous = target.putIfAbsent(key, value);
                if (previous != null && !previous.equals(value)) {
                    conflicts.add(locale + ":" + key + " (" + domain + ")");
                }
            }
        }
    }

    private static Set<String> difference(Set<String> left, Set<String> right) {
        Set<String> result = new TreeSet<>(left);
        result.removeAll(right);
        return result;
    }

    record Report(int used, Set<String> missingEnglish, Set<String> missingChinese, Set<String> unused,
        Set<String> conflicts) {
        String format() {
            var report = new StringBuilder("Source keys: ").append(used).append('\n');
            append(report, "Missing en_US", missingEnglish);
            append(report, "Missing zh_CN", missingChinese);
            append(report, "Conflicting duplicates", conflicts);
            append(report, "Unused (either lang file)", unused);
            return report.toString();
        }

        private static void append(StringBuilder report, String heading, Set<String> keys) {
            report.append(heading).append(" (").append(keys.size()).append(")\n");
            keys.forEach(key -> report.append("  ").append(key).append('\n'));
        }
    }
}
