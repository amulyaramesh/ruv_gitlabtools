package com.sf.asfcitools

import groovy.io.FileType

import java.util.regex.Matcher
import java.util.regex.Pattern

class FileTools {
    /**
     * Copy file from source to target.
     * Source file must exist.
     * Target base dir must exist.
     * @param source
     * @param target
     * @return
     */
    static boolean copyFile(String source, String target) {
        def sourceFile = new File(source)
        if ( sourceFile.exists() && sourceFile.isFile() ) {
            def targetFile = new File(target)
            def parentTargetDir = targetFile.parentFile
            if (!parentTargetDir.exists()) {
                parentTargetDir.mkdirs()
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            targetFile.createNewFile()
            targetFile << sourceFile.bytes
            return true
        }
        return false
    }

    /**
     * Copy directory from source to target.
     * Source dir must exist.
     * @param source
     * @param target
     */
    static void copyDir(String source, String target) {
        File sourceDir = new File(source)
        File targetDir = new File(target)

        //Create target dir
        if ( !targetDir.exists() ){
            targetDir.mkdirs()
        }

        //Copying files
        sourceDir.eachFile(FileType.FILES){ File sourceEntry ->
            File targetEntry = new File(targetDir,sourceEntry.getName())
            targetEntry.bytes = sourceEntry.bytes
        }
        //Copy directories
        sourceDir.eachFile(FileType.DIRECTORIES){File sourceEntry ->
            File targetEntry = new File(targetDir, sourceEntry.getName())
            copyDir(sourceEntry.getAbsolutePath(), targetEntry.getAbsolutePath())
        }
    }

    /**
     * Deletes the content of a directory (including all sub-directories).
     * @param target
     */
    static void deleteDir(String target, List<String> excludedNames = null) {
        File targetDir = new File(target)

        for ( File file: targetDir.listFiles() ) {
            if ( (null == excludedNames) || (!excludedNames.contains(file.getName())) ) {
                if (file.isDirectory()) {
                    FileTools.deleteDir(file.getAbsolutePath());
                }
                file.delete();
            }
        }
    }

    /**
     * Joins the path elements to one joined string
     * @param pathElements
     * @return joined pathes
     */
    static String joinPath(List<String> pathElements) {
        String joined = pathElements.findAll({it != null && (!it.trim().isEmpty())}).join(System.getProperty('file.separator'))
        return joined
    }

    /**
     * Replace variables in a string.
     * The variables are defined like @{variablename}.
     * Changing the variable value to uppercase resp. lowercase can be done via:
     *   @{variablename.tolowercase}
     *   @{variablename.touppercase}
     *   @{variablename.inUrl}: replaces spaces with %20
     * @param text
     * @param variables
     * @param env
     * @return
     */
    static String resolveVariables(String text, Map<String, Object> variables, Map<String, Object> env) {
        Pattern pattern = Pattern.compile(/\@\{([a-zA-Z0-9_.-]+)\}/)
        Matcher matcher = text =~ pattern
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String statement = matcher.group(1)
            String variable = statement
            if ( variable.toLowerCase().endsWith('.toLowerCase'.toLowerCase()) ||
                 variable.toLowerCase().endsWith('.toUpperCase'.toLowerCase()) ||
                 variable.toLowerCase().endsWith('.inUrl'.toLowerCase())) {
                variable = variable.substring(0, variable.lastIndexOf('.'))
            }

            String value = variables[variable]
            if ( null == value ) {
                value = env[variable]
            }
            if (null == value) {
                Output.logWarn("Could not resolve variable '${statement}'. Use an empty string as value.")
                value = ''
            }
            if ( statement.toLowerCase().endsWith('.toLowerCase'.toLowerCase()) ) {
                value = value.toLowerCase()
            }
            else
            if ( statement.toLowerCase().endsWith('.toUpperCase'.toLowerCase()) ) {
                value = value.toUpperCase()
            }
            else
            if ( statement.toLowerCase().endsWith('.inUrl'.toLowerCase()) ) {
                value = value.replaceAll(' ', '%20')
            }
            matcher.appendReplacement(sb, value);
        }
        matcher.appendTail(sb);
        return sb.toString()
    }

    /**
     * Searches for files or directories that match to a pattern.
     * @param baseDir
     * @param type
     * @param pattern
     * @return List with found absolute path names
     */
    static List<String> search(String baseDir, FileType type, String pattern) {
        Pattern matchPattern = Pattern.compile(pattern)

        List<String> found = new ArrayList<>()
        File dir = new File(baseDir)
        if ( dir.exists() ) {
            dir.traverse(type: type, maxDepth: -1, nameFilter: matchPattern) {
                found.add(it.absolutePath.replaceAll('\\\\', '/'))
            }
        }
        return found
    }
}
