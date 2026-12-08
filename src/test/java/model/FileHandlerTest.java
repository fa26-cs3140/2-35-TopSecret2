package model;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Scanner;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class FileHandlerTest {
    Scanner scnr;


    /**
     * Testing when querying for a cipher key file
     */
    @Test
    void getCipherLinesList() {
        try {
            Scanner scnr = new Scanner(new File("src/main/resources/ciphers/key.txt"));
            ArrayList<String> expectedLines = new ArrayList<>();
            while (scnr.hasNextLine()) {
                expectedLines.add(scnr.nextLine());
            }

            ArrayList<String> actualLines = FileHandler.getFileLinesList("key.txt", FileHandler.FileTypes.CIPHER);

            assertArrayEquals(expectedLines.toArray(), actualLines.toArray());
        } catch (FileNotFoundException e) {
            assertEquals(1, 0, "Exception: " + e.getMessage());
        }
    }

    /**
     * Testing when querying for a data file
     */
    @Test
    void getFileLinesList2() {
        try {
            Scanner scnr = new Scanner(new File("src/main/resources/data/carnivore.cip"));
            ArrayList<String> expectedLines = new ArrayList<>();
            while (scnr.hasNextLine()) {
                expectedLines.add(scnr.nextLine());
            }
            System.out.println(expectedLines);
            ArrayList<String> actualLines = FileHandler.getFileLinesList("carnivore.cip", FileHandler.FileTypes.DATA);

            assertArrayEquals(expectedLines.toArray(), actualLines.toArray());
        } catch (FileNotFoundException e) {
            assertEquals(1, 0, "Exception: " + e.getMessage());
        }


    }

    /**
     * Testing when querying for a data file
     */
    @Test
    void getFileLinesList3() {
        try {
            Scanner scnr = new Scanner(new File("src/main/resources/data/cointelpro.cip"));
            ArrayList<String> expectedLines = new ArrayList<>();
            while (scnr.hasNextLine()) {
                expectedLines.add(scnr.nextLine());
            }

            ArrayList<String> actualLines = FileHandler.getFileLinesList("cointelpro.cip", FileHandler.FileTypes.DATA);

            assertArrayEquals(expectedLines.toArray(), actualLines.toArray());
        } catch (FileNotFoundException e) {
            assertEquals(1, 0, "Exception: " + e.getMessage());
        }
    }


    /**
     * Testing when querying for a non-existent file
     */
    @Test
    void getFileLinesList4() {
        ArrayList<String> actualLines = FileHandler.getFileLinesList("example.cip", FileHandler.FileTypes.DATA);
        assertNull(actualLines);
    }


    /**
     * Testing when asking for list of file names in data directory
     */
    @Test
    void listDataFiles() {
        File folder = new File("src/main/resources/data");
        ArrayList<String> expected = new ArrayList<>(Arrays.asList(folder.list()));
        ArrayList<String> actual = FileHandler.listDataFiles();

        assertArrayEquals(expected.toArray(), actual.toArray());
    }

    /**
     * Testing the default constructor.
     */
    @Test
    void defaultConstructor() {
        assertNotNull(new FileHandler());
    }

    /**
     * Testing listDataFiles when the classes come from a jar:
     * the jar branch lists only files directly inside data/.
     */
    @Test
    void listDataFilesFromJar(@TempDir File tempDir) throws Exception {
        // Find the classes dir from FileHandler, not from the
        // test class, so this works under Gradle too.
        File classesDir = new File(FileHandler.class
                .getProtectionDomain().getCodeSource().getLocation().toURI());
        assertTrue(new File(classesDir, "model/FileHandler.class").exists());

        File jarFile = new File(tempDir, "topsecret.jar");
        try (JarOutputStream jar = new JarOutputStream(new FileOutputStream(jarFile))) {
            addToJar(jar, classesDir, "model/FileHandler.class");
            addToJar(jar, classesDir, "model/FileHandler$FileTypes.class");
            jar.putNextEntry(new JarEntry("data/"));
            jar.closeEntry();
            addResourceToJar(jar, "data/carnivore.cip");
            addResourceToJar(jar, "data/cointelpro.cip");
            jar.putNextEntry(new JarEntry("data/nested/"));
            jar.closeEntry();
            jar.putNextEntry(new JarEntry("data/nested/inner.txt"));
            jar.write("nested".getBytes());
            jar.closeEntry();
            jar.putNextEntry(new JarEntry("other.txt"));
            jar.write("other".getBytes());
            jar.closeEntry();
        }

        // Load FileHandler from the jar only, so the jar branch runs.
        URLClassLoader loader = new URLClassLoader(
                new URL[]{jarFile.toURI().toURL()}, null);
        try {
            Class<?> jarHandler = Class.forName("model.FileHandler", true, loader);
            Method listDataFiles = jarHandler.getMethod("listDataFiles");
            @SuppressWarnings("unchecked")
            ArrayList<String> actual =
                    (ArrayList<String>) listDataFiles.invoke(null);

            assertNotNull(actual);
            assertTrue(actual.contains("carnivore.cip"));
            assertTrue(actual.contains("cointelpro.cip"));
            assertFalse(actual.contains("inner.txt"));
            assertFalse(actual.contains("nested/inner.txt"));
            assertFalse(actual.contains("other.txt"));
        } finally {
            loader.close();
        }
    }

    private void addToJar(JarOutputStream jar, File classesDir, String entry)
            throws IOException {
        jar.putNextEntry(new JarEntry(entry));
        Files.copy(new File(classesDir, entry).toPath(), jar);
        jar.closeEntry();
    }

    // Data files come from the classpath resources, not from the
    // classes dir: under Gradle they live in build/resources/main,
    // not in build/classes/java/main.
    private void addResourceToJar(JarOutputStream jar, String entry)
            throws IOException {
        jar.putNextEntry(new JarEntry(entry));
        try (java.io.InputStream in =
                     FileHandler.class.getResourceAsStream("/" + entry)) {
            assertNotNull(in, entry + " not found on classpath");
            in.transferTo(jar);
        }
        jar.closeEntry();
    }
}
