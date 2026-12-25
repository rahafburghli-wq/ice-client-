package com.iceclient.launcher.mods;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Installs the Ice-owned native Core mod into the selected Bedrock instance.
 * The library itself is packaged in the APK's ARM64 nativeLibraryDir and is
 * loaded by Android Preloader in the Minecraft process.
 */
public final class IceCoreModInstaller {
    private static final String MOD_FOLDER = "ice_client_core";
    private static final String LIBRARY = "libice_client_core.so";
    private static final String MANIFEST = "{\n"
            + "  \"type\": \"preload-native\",\n"
            + "  \"name\": \"Ice Client Core\",\n"
            + "  \"author\": \"Ice\",\n"
            + "  \"version\": \"0.1.0\",\n"
            + "  \"entry\": \"libice_client_core.so\",\n"
            + "  \"minecraft_versions\": []\n"
            + "}\n";

    private IceCoreModInstaller() {}

    public static boolean install(Context context, File modsDirectory) throws IOException {
        if (context == null || modsDirectory == null) {
            throw new IOException("Select a Minecraft instance before installing Ice Core.");
        }

        File source = new File(context.getApplicationInfo().nativeLibraryDir, LIBRARY);
        if (!source.isFile() || source.length() < 1024) {
            throw new IOException("Ice Core native runtime is missing from this APK build.");
        }

        if (!modsDirectory.exists() && !modsDirectory.mkdirs()) {
            throw new IOException("Could not create the selected instance's mods folder.");
        }
        if (!modsDirectory.isDirectory()) {
            throw new IOException("The selected instance's mods path is not a directory.");
        }

        File destination = new File(modsDirectory, MOD_FOLDER);
        if (!destination.exists() && !destination.mkdirs()) {
            throw new IOException("Could not create the Ice Core mod folder.");
        }
        if (!destination.isDirectory()) {
            throw new IOException("An incompatible file already occupies the Ice Core mod folder.");
        }

        copyAtomically(source, new File(destination, LIBRARY));
        writeAtomically(new File(destination, "manifest.json"), MANIFEST);
        return true;
    }

    private static void copyAtomically(File source, File destination) throws IOException {
        File temp = new File(destination.getParentFile(), destination.getName() + ".ice-tmp");
        try (FileInputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            output.getFD().sync();
        }
        if (!temp.setReadable(true, false) || !temp.setExecutable(true, false)) {
            temp.delete();
            throw new IOException("Could not set permissions on Ice Core native library.");
        }
        replace(temp, destination);
    }

    private static void writeAtomically(File destination, String content) throws IOException {
        File temp = new File(destination.getParentFile(), destination.getName() + ".ice-tmp");
        try (FileOutputStream output = new FileOutputStream(temp)) {
            output.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        if (!temp.setReadable(true, false)) {
            temp.delete();
            throw new IOException("Could not set permissions on Ice Core manifest.");
        }
        replace(temp, destination);
    }

    private static void replace(File source, File destination) throws IOException {
        try {
            Files.move(source.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicFailure) {
            try {
                Files.move(source.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException fallbackFailure) {
                fallbackFailure.addSuppressed(atomicFailure);
                throw new IOException("Could not install Ice Core into the selected instance.", fallbackFailure);
            }
        }
    }
}
