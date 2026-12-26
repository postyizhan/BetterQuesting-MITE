package com.github.postyizhan.betterquesting.api2.client.gui.controls.filters;

import com.github.postyizhan.betterquesting.api2.client.gui.controls.IFieldFilter;
import java.util.regex.Pattern;

public class FieldFilterString implements IFieldFilter<String> {
    public static final FieldFilterString INSTANCE = new FieldFilterString(null);

    private final Pattern forbidden;

    public FieldFilterString(String regex) {
        this.forbidden = regex == null ? null : Pattern.compile(regex);
    }

    @Override
    public boolean isValid(String input) {
        return forbidden == null || !forbidden.matcher(input).find();
    }

    @Override
    public String filterText(String input) {
        return forbidden == null ? input : forbidden.matcher(input).replaceAll("");
    }

    @Override
    public String parseValue(String input) {
        return input;
    }
}
