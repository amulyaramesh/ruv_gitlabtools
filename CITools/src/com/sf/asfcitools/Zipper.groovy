package com.sf.asfcitools

import java.nio.file.FileSystems
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.PathMatcher
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class Zipper {
    private String workingDir = '.'
    private final String to
    private final def zipEntries = []
    private final List<PathMatcher> includes = []
    private final List<PathMatcher> excludes = []

    private Zipper(String to) {
        this.to = to
    }

    static Zipper zip(String to) {
        new Zipper(to)
    }

    /**
     * Extracts all files from a zip.
     * @param fileName
     * @param to
     * @return true for success
     */
    static boolean unzip(String from, String to) {
        if ( new File(from).exists() ) {
            byte[] buffer = new byte[1024]
            ZipInputStream zis = new ZipInputStream(new FileInputStream(from))
            ZipEntry zipEntry = zis.getNextEntry()
            while (zipEntry != null) {
                File newFile = new File(FileTools.joinPath([to, zipEntry.name]))
                if (zipEntry.isDirectory()) {
                    if (!newFile.isDirectory() && !newFile.mkdirs()) {
                        throw new IOException("Error creating directory " + newFile)
                    }
                }
                else {
                    //Fix for Windows-created archives
                    File parent = newFile.parentFile
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("Error creating directory " + parent)
                    }

                    //Write file content
                    FileOutputStream fos = new FileOutputStream(newFile)
                    int len = 0
                    while ((len = zis.read(buffer)) > 0) {
                        fos.write(buffer, 0, len)
                    }
                    fos.close()
                }
                zipEntry = zis.getNextEntry()
            }
            zis.closeEntry()
            zis.close()
            return true
        }
        return false
    }

    /**
     * Extracts all template files from a zip.
     * Only text files are allowed in the zip, as settings/placeholder/variables are
     * replaced in the files.
     * @param fileName
     * @param to
     * @param variables
     * @return true for success
     */
    static boolean unzipTemplateArchive(String from, String to, Map<String, Object> variables, Map<String, Object> env) {
        if ( new File(from).exists() ) {
            byte[] buffer = new byte[1024]
            ZipInputStream zis = new ZipInputStream(new FileInputStream(from))
            ZipEntry zipEntry = zis.getNextEntry()
            while (zipEntry != null) {
                File newFile = new File(FileTools.joinPath([to, zipEntry.name]))
                if (zipEntry.isDirectory()) {
                    if (!newFile.isDirectory() && !newFile.mkdirs()) {
                        throw new IOException("Error creating directory " + newFile)
                    }
                }
                else {
                    //Fix for Windows-created archives
                    File parent = newFile.parentFile
                    if (!parent.isDirectory() && !parent.mkdirs()) {
                        throw new IOException("Error creating directory " + parent)
                    }

                    //Write file content
                    FileOutputStream fos = new FileOutputStream(newFile)
                    int len = 0
                    while ((len = zis.read(buffer)) > 0) {
                        fos.write(buffer, 0, len)
                    }
                    fos.close()

                    //Replace settings/placeholder/variables
                    String content = newFile.getText('UTF-8')
                    content = FileTools.resolveVariables(content, variables, env)

                    newFile.withWriter { writer ->
                        writer << content
                    }
                }
                zipEntry = zis.getNextEntry()
            }
            zis.closeEntry()
            zis.close()
            return true
        }
        return false
    }

    /**
     * Extracts a single file from a zip.
     * @param from
     * @param fileName
     * @param targetFileName
     * @return true for success
     */
    static boolean unzip(String from, String fileName, String targetFileName) {
        ZipFile zipFile = new java.util.zip.ZipFile(new File(from))
        boolean found = false
        zipFile.entries().findAll { !it.directory }.each {
            if ( it.getName() == fileName ) {
                InputStream inputStream = zipFile.getInputStream(it)
                FileOutputStream outputStream = new FileOutputStream(targetFileName)

                int bytesRead = -1
                int BUFFER_SIZE = 16384 // 16KB buffer size
                byte[] buffer = new byte[BUFFER_SIZE]
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                }

                outputStream.close()
                inputStream.close()

                found = true
            }
        }
        return found
    }

    Zipper workingDir(String workingDir) {
        this.workingDir = workingDir
        this
    }

    @SuppressWarnings('unused')
    Zipper include(String pattern) {
        includes << FileSystems.default.getPathMatcher("glob:$pattern")
        this
    }

    Zipper exclude(String pattern) {
        excludes << FileSystems.default.getPathMatcher("glob:$pattern")
        this
    }

    int files(String... paths) {
        int countAddedFiles = 0
        ZipOutputStream zipOutputStream = new ZipOutputStream(new FileOutputStream(this.to))
        zipOutputStream.withStream {
            paths.each {
                //countAddedFiles = zipTree(Paths.get(workingDir, it), zipOutputStream)
                Path root = ('.' != it) ? Paths.get(workingDir, it) : Paths.get(workingDir)
                countAddedFiles = zipTree(root, zipOutputStream)
            }
            zipOutputStream.finish()
        }
        return countAddedFiles
    }

    private boolean isIncluded(Path path) {
        includes.isEmpty() || includes.any{ it.matches(path) }
    }

    private boolean isExcluded(Path path) {
        !excludes.isEmpty() && excludes.any { it.matches(path) }
    }

    private int zipTree(Path root, ZipOutputStream zipOutputStream) {
        int countAddedFiles = 0
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
            FileVisitResult visitFile(Path path, BasicFileAttributes attrs) throws IOException {

                Path relPath = root.relativize(path).normalize()
                String pathInZip = (relPath as String).replaceAll("\\\\", '/')

                //Normally, checking the relative path should be enough
                if (zipEntries.contains(pathInZip) || isExcluded(path) || isExcluded(relPath))
                    return FileVisitResult.CONTINUE

                //Normally, checking the relative path should be enough
                if (isIncluded(path) || isIncluded(relPath))
                    addEntry(pathInZip, path)

                return FileVisitResult.CONTINUE
            }

            private void addEntry(String pathInZip, Path path) {
                zipOutputStream.putNextEntry(new ZipEntry(pathInZip))
                if (path.toFile().isFile()) {
                    path.toFile().withInputStream { fileStream ->
                        zipOutputStream << fileStream
                    }
                }
                zipOutputStream.closeEntry()
                zipEntries << pathInZip
                countAddedFiles++
            }
        })

        return countAddedFiles
    }
}
