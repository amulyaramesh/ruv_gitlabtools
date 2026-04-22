package com.sf.asfcitools

/**
 * Differences of all files determined via git diff
 */
class GitDiffResults {
    //Map of file names to diff result
    private HashMap<String, GitDiffResult> results = [:]

    /**
     *
     * @param resultFileName
     */
    GitDiffResults(String resultFileName) {
        this.readDiffResults(resultFileName)
    }

    /**
     * Adds a diff result for one file to the cache
     * @param result
     */
    void addResult(GitDiffResult result) {
        this.results.put(result.toFileName, result)
    }

    /**
     * Returns the diff result for one file from the cache.
     * @param fileName
     * @return null if there is no git diff result for that file
     */
    GitDiffResult getResult(String fileName) {
        return this.results.get(fileName)
    }

    /**
     * Reads the whole git diff result between two commits
     * @param resultFileName
     * @return
     */
    public readDiffResults(String resultFileName) {
        //Read result from file
        File gitDiffResultFile = new File(resultFileName)
        if ( ! gitDiffResultFile.exists() ) {
            throw new RuntimeException("Missing git diff result file ${resultFileName}")
        }
        gitDiffResultFile.withReader { reader ->
            StringBuffer fileContent = null
            String line
            while ((line = reader.readLine()) != null) {
                if (line.startsWith('diff --git a/')) {
                    if ( null != fileContent ) {
                        GitDiffResult diffResult = new GitDiffResult(fileContent.toString())
                        this.addResult(diffResult)
                        fileContent = null
                    }
                    if ( null == fileContent ) {
                        fileContent = new StringBuffer()
                    }
                }
                if ( 0 < fileContent.length()) {
                    fileContent.append(System.lineSeparator())
                }
                fileContent.append(line)
            }
            //Add last entry
            if ( null != fileContent ) {
                GitDiffResult diffResult = new GitDiffResult(fileContent.toString())
                this.addResult(diffResult)
            }
        }
    }
}
