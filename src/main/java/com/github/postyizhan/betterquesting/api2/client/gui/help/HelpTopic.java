package com.github.postyizhan.betterquesting.api2.client.gui.help;

import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import java.util.Objects;
import javax.annotation.Nonnull;

public class HelpTopic {
    private final String title;
    private final String description;

    public HelpTopic(@Nonnull String title, @Nonnull String description) {
        this.title = Objects.requireNonNull(title, "title");
        this.description = Objects.requireNonNull(description, "description");
    }

    public String getTitle() {
        return QuestTranslation.translate(title);
    }

    public String getDescription() {
        return QuestTranslation.translate(description);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof HelpTopic ht)) return false;
        return ht.title.equals(this.title) && ht.description.equals(this.description);
    }

    @Override
    public int hashCode() {
        return Objects.hash(title, description);
    }
}
