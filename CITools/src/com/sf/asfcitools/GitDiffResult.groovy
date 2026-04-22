package com.sf.asfcitools

/**
 * A hunk in a git diff result
 */
class Hunk {
    /**
     * Analyzes a hunk header for a git diff result hunk.
     * Example header: @@ -34,6 +34,8 @@
     * See also: https://www.atlassian.com/git/tutorials/saving-changes/git-diff
     * @param hunkHeader
     * @return
     */
    static Hunk analyzeHunk(String hunkHeader) {
        String[] hunkParts = hunkHeader.split(/\s+/)
        boolean isStart = true
        int numberLines = 0
        Hunk hunk = new Hunk()
        hunkParts.each {hunkPart ->
            String beginLine
            if ( ! hunkPart.contains(',')) {
                beginLine = hunkPart.substring(1 )
            }
            else {
                beginLine = hunkPart.substring(1, hunkPart.indexOf(','))
            }

            if ( ! hunkPart.contains(',')) {
                numberLines = 1
            }
            else {
                numberLines = Integer.parseInt(hunkPart.substring(hunkPart.indexOf(',') + 1 ))
            }

            if ( isStart ) {
                if ( 0 == numberLines ) {
                    hunk.toIsNew = true
                    numberLines = 1
                }
                hunk.baseBeginLine = Integer.parseInt(beginLine)
                hunk.baseNumberLines = numberLines
                hunk.baseEndLine = hunk.baseBeginLine + numberLines - 1
            }
            else
            {
                if ( 0 == numberLines ) {
                    hunk.toIsDeleted = true
                    numberLines = 1
                }
                hunk.toBeginLine = Integer.parseInt(beginLine)
                hunk.toNumberLines = numberLines
                hunk.toEndLine = hunk.toBeginLine + numberLines - 1
            }
            isStart = false
        }

        hunk.toToBaseDeltaLines = 0
        if ( hunk.toIsNew ) {
            hunk.toToBaseDeltaLines = -1 * hunk.toNumberLines
        }
        else
        if ( hunk.toIsDeleted ) {
            hunk.toToBaseDeltaLines = +1 * hunk.baseNumberLines
        }
        else {
            hunk.toToBaseDeltaLines = hunk.baseNumberLines - hunk.toNumberLines
        }

        return hunk
    }

    public int baseBeginLine
    public int baseNumberLines
    public int baseEndLine
    public int toNumberLines
    public int toBeginLine
    public int toEndLine
    public boolean toIsNew
    public boolean toIsDeleted
    public int toToBaseDeltaLines

    @Override
    String toString() {
        return "Hunk: baseBeginLine: ${baseBeginLine}, baseEndLine: ${baseEndLine}, toBeginLine: ${toBeginLine}, toEndLine: ${toEndLine}"
    }
}

/**
 * The differences of a file created from git diff.
 */
class GitDiffResult {
    public String baseFileName
    public String toFileName
    Boolean toIsNew = false
    Boolean toIsDeleted = false
    //Map of lines to hunks
    public LinkedHashMap<Integer, Hunk> hunks = new LinkedHashMap<>()

    /**
     * Reads the git diff result and sets members.
     * See also: https://www.atlassian.com/git/tutorials/saving-changes/git-diff
     * @param fileContent whole content of git diff for one single file
     */
    GitDiffResult(String fileContent) {
        List<String> lines = fileContent.split(System.lineSeparator())

        boolean isContent = false
        lines.each {line ->
            if ( line.startsWith('diff --git a/') ) {
                //File name line
                this.baseFileName = line.substring('diff --git a/'.length(), line.indexOf(' b/'))
                this.toFileName = line.substring(line.indexOf(' b/') + ' b/'.length())
                Output.logDebug("  Handle diff file ${this.toFileName}")

                isContent = false
            }

            if ( !isContent ) {
                if ( line.startsWith('similarity index ') ) {
                    //Ignored
                }
                else
                if ( line.startsWith('rename from ') ) {
                    //Ignored
                }
                else
                if ( line.startsWith('rename to ') ) {
                    //Ignored
                }
                else
                if ( line.startsWith('index ') ) {
                    //Ignored
                }
                else
                if ( line.startsWith('--- ') ) {
                    //Add/remove/changed
                    String content = line.substring('--- '.length() + 'a/'.length())
                    if ( '/dev/null'.equalsIgnoreCase(content) ) {
                        this.toIsNew = true
                    }
                }
                else
                if ( line.startsWith('+++ ') ) {
                    //Add/remove/changed
                    String content = line.substring('+++ '.length() + 'b/'.length())
                    if ( '/dev/null'.equalsIgnoreCase(content) ) {
                        this.toIsDeleted = true
                    }
                }
            }

            if ( line.startsWith('@@ ') ) {
                String hunkHeader = line.substring('@@ '.length(), line.indexOf(' @@'))
                Hunk hunk = Hunk.analyzeHunk(hunkHeader)
                this.hunks.put(hunk.toBeginLine, hunk)
                if ( hunk.toIsNew ) {
                    Output.logDebug("    Found base hunk line from ${hunk.baseBeginLine} to ${hunk.baseEndLine} (${hunk.baseNumberLines} lines) matching to to-hunk line from ${hunk.toBeginLine} to ${hunk.toEndLine} (${hunk.toNumberLines} lines). Delta between base and to is ${hunk.toToBaseDeltaLines}. The hunk is new in to.")
                }
                else
                if ( hunk.toIsDeleted ) {
                    Output.logDebug("    Found base hunk line from ${hunk.baseBeginLine} to ${hunk.baseEndLine} (${hunk.baseNumberLines} lines) matching to to-hunk line from ${hunk.toBeginLine} to ${hunk.toEndLine} (${hunk.toNumberLines} lines). Delta between base and to is ${hunk.toToBaseDeltaLines}. The hunk has been deleted in to.")
                }
                else {
                    Output.logDebug("    Found base hunk line from ${hunk.baseBeginLine} to ${hunk.baseEndLine} (${hunk.baseNumberLines} lines) matching to to-hunk line from ${hunk.toBeginLine} to ${hunk.toEndLine} (${hunk.toNumberLines} lines). Delta between base and to is ${hunk.toToBaseDeltaLines}.")
                }
                isContent = true
            }
            else {
                //Content lines are ignored.
            }
        }
    }

    /**
     * Returns all hunks that belong to this and all previous lines.
     * @param line
     * @return
     */
    List<Hunk> getHunksBeforeLine(int line) {
        List<Hunk> beforeHunks = new ArrayList<>()
        for ( Hunk hunk : this.hunks.values() ) {
            if ( hunk.toBeginLine >= line ) {
                break
            }
            beforeHunks.add(hunk)
        }
        return beforeHunks
    }

    /**
     * Determines all hunks that start within a violation begin and end line
     * @param beginLine
     * @param endLine
     * @return
     */
    List<Hunk> getHunksForLines(int beginLine, int endLine) {
        List<Hunk> hunks = new ArrayList<>();
        for ( Hunk hunk : this.hunks.values() ) {
            //The hunk should end after the violation begins
            if ( hunk.toEndLine < beginLine ) {
                continue
            }
            //The hunk must begin in a line for which the violation is reported
            if ( (hunk.toBeginLine <= beginLine) && (hunk.toBeginLine <= endLine) ) {
                hunks.add(hunk)
            }
            //If the hunk begins after a reported violation stop the loop
            if ( hunk.toBeginLine > endLine ) {
                break
            }
        }
        return hunks
    }

    /**
     * Determines the line number in the base file based
     * on the line number in the to file.
     * @param toBeginLine
     * @return
     */
    int getBaseLineNumberFor(int toBeginLine) {
        List<Hunk> beforeHunks = getHunksBeforeLine(toBeginLine)
        int baseBeginLine = toBeginLine
        beforeHunks.each {hunk ->
            baseBeginLine = baseBeginLine + hunk.toToBaseDeltaLines
        }
        return baseBeginLine
    }

    @Override
    String toString() {
        return "GitDiffResult: baseFileName: ${baseFileName}, toFileName: ${toFileName}, toIsNew: ${toIsNew}, toIsDeleted: ${toIsDeleted}, " + this.hunks.toString()
    }
}
