package com.github.postyizhan.betterquesting.api2.client.gui.panels.lists;

import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import java.io.File;
import java.io.FileFilter;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public abstract class CanvasFileDirectory extends CanvasSearch<File, File> {
    private static final FileSort SORTER = new FileSort();
    private final FileFilter filter;
    private File curDir;

    public CanvasFileDirectory(IGuiRect rect, File dirStart, FileFilter filter) {
        super(rect);
        this.filter = filter;
        this.curDir = dirStart;
        if (curDir != null && !curDir.isDirectory()) {
            curDir = curDir.getParentFile();
        }
    }

    public void setCurDirectory(File file) {
        curDir = file;
        this.refreshSearch();
        this.scrollY.writeValue(0F);
    }

    @Override
    protected Iterator<File> getIterator() {
        File[] files;
        if (curDir == null) {
            files = File.listRoots();
        } else {
            files = !curDir.isDirectory() ? new File[0] : curDir.listFiles(filter);
        }
        if (files == null) files = new File[0];
        List<File> fList = Arrays.asList(files);
        fList.sort(SORTER);
        return fList.iterator();
    }

    @Override
    protected void queryMatches(File value, String query, ArrayDeque<File> results) {
        if (value.getName().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) {
            results.add(value);
        }
    }

    private static final class FileSort implements Comparator<File> {
        @Override
        public int compare(File f1, File f2) {
            if (f1 == null || f2 == null) return 0;
            if (f1.isDirectory() == f2.isDirectory()) {
                return f1.getName().toLowerCase(Locale.ROOT).compareTo(f2.getName().toLowerCase(Locale.ROOT));
            }
            return f1.isDirectory() ? -1 : 1;
        }
    }
}
