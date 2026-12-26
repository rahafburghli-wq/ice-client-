package com.iceclient.app;

import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import static org.junit.Assert.*;

public class ImportedFileOperationsTest {
    @Test public void deletesSelectedLibraryFile() throws Exception {
        File root = new File(System.getProperty("java.io.tmpdir"), "ice-delete-test-" + System.nanoTime());
        assertTrue(root.mkdirs());
        File target = new File(root, "resource.mcpack");
        try (FileOutputStream out = new FileOutputStream(target)) { out.write(new byte[]{1,2,3}); }
        ImportedFileOperations.delete(root, target);
        assertFalse(target.exists());
        assertTrue(root.delete());
    }

    @Test public void refusesFileOutsideLibrary() throws Exception {
        File root = new File(System.getProperty("java.io.tmpdir"), "ice-delete-root-" + System.nanoTime());
        File outside = new File(System.getProperty("java.io.tmpdir"), "ice-delete-outside-" + System.nanoTime());
        assertTrue(root.mkdirs());
        try (FileOutputStream out = new FileOutputStream(outside)) { out.write(1); }
        try {
            ImportedFileOperations.delete(root, outside);
            fail("Expected path validation to refuse an outside file.");
        } catch (IOException expected) {
            assertTrue(outside.isFile());
        } finally {
            outside.delete();
            root.delete();
        }
    }

    @Test public void reportsAlreadyRemovedFile() throws Exception {
        File root = new File(System.getProperty("java.io.tmpdir"), "ice-delete-missing-" + System.nanoTime());
        assertTrue(root.mkdirs());
        File target = new File(root, "missing.levipack");
        try {
            ImportedFileOperations.delete(root, target);
            fail("Expected missing file to be refused.");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("not inside"));
        } finally {
            root.delete();
        }
    }
}
