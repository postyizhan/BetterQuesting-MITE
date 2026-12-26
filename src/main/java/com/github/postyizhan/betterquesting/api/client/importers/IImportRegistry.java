package com.github.postyizhan.betterquesting.api.client.importers;

import java.util.List;

/**
 * Registry of quest importers available in {@code GuiImporters}.
 */
public interface IImportRegistry {
    void registerImporter(IImporter importer);

    List<IImporter> getImporters();
}
