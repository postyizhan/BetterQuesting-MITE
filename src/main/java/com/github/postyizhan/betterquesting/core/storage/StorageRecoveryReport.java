package com.github.postyizhan.betterquesting.core.storage;

import com.github.postyizhan.betterquesting.core.storage.json.JsonDocuments;
import com.github.postyizhan.betterquesting.platform.api.WorldStorage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/** Recovery decisions for a single world startup. */
public final class StorageRecoveryReport {
    public static final String PATH = "StorageRecoveryReport.json";

    private final List<Recovery> recoveries = new ArrayList<>();

    public void record(Recovery recovery) {
        recoveries.add(recovery);
    }

    public List<Recovery> recoveries() {
        return List.copyOf(recoveries);
    }

    public Summary summary() {
        long restored = 0;
        long isolated = 0;
        long discarded = 0;
        long unknown = 0;
        for (Recovery recovery : recoveries) {
            if (recovery.source().isPresent()) restored++;
            isolated += recovery.isolated().size();
            if (recovery.discardedEntries().isPresent()) {
                discarded += recovery.discardedEntries().getAsInt();
            } else {
                unknown++;
            }
        }
        return new Summary(restored, isolated, discarded, unknown);
    }

    /** Keeps the most recent startup report that contains a recovery decision. */
    public void save(WorldStorage storage) throws IOException {
        if (recoveries.isEmpty()) return;
        Summary summary = summary();
        storage.writeAtomically(PATH, output -> {
            var json = JsonDocuments.writer(output);
            json.beginObject();
            json.name("restoredFiles").value(summary.restoredFiles());
            json.name("isolatedFiles").value(summary.isolatedFiles());
            json.name("discardedEntries").value(summary.discardedEntries());
            json.name("filesWithUnknownEntryCount").value(summary.filesWithUnknownEntryCount());
            json.name("recoveries").beginArray();
            for (Recovery recovery : recoveries) {
                json.beginObject();
                json.name("path").value(recovery.path());
                json.name("source").value(recovery.source().orElse(null));
                json.name("loadedEntries").value(recovery.loadedEntries());
                json.name("discardedEntries");
                if (recovery.discardedEntries().isPresent()) {
                    json.value(recovery.discardedEntries().getAsInt());
                } else {
                    json.nullValue();
                }
                json.name("isolated").beginArray();
                for (String path : recovery.isolated()) json.value(path);
                json.endArray();
                json.name("detail").value(recovery.detail());
                json.endObject();
            }
            json.endArray();
            json.endObject();
            json.flush();
        }, JsonDocuments::parseObject);
    }

    /**
     * Discarded entries count recognizable records in the rejected active version. Previous
     * generations are excluded from that count. Unreadable input makes the count unknown.
     */
    public record Recovery(String path, Optional<String> source, int loadedEntries,
                           OptionalInt discardedEntries, List<String> isolated, String detail) {
        public Recovery {
            isolated = List.copyOf(isolated);
        }
    }

    public record Summary(long restoredFiles, long isolatedFiles, long discardedEntries,
                          long filesWithUnknownEntryCount) {}
}
