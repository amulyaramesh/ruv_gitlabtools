package com.sf.asfcitools.codeanalyzer

import com.sf.asfcitools.FileTools
import com.sf.asfcitools.GitDiffResult
import com.sf.asfcitools.GitDiffResults
import com.sf.asfcitools.Hunk
import com.sf.asfcitools.Output

/**
 * A Code Analyzer report class that checks if the violations also
 * exist in the base report.
 * For each read violation, a key for this violation is created.
 * Then it is checked if this key exists also in the base report.
 */
class CodeAnalyzerToReport extends CodeAnalyzerViolationHandlerReport {
    String baseProjectSubDir
    CodeAnalyzerBaseReport baseReport
    String toReportPath
    String toProjectSubDir
    GitDiffResults diffResults
    CodeAnalyzerNewReport newReport

    List<Map<String, Object>> newViolations

    /**
     * @param toReportPath
     * @param baseProjectSubDir
     * @param baseReport
     * @param toProjectSubDir
     * @param diffResults
     * @param newReport
     */
    CodeAnalyzerToReport(String baseProjectSubDir, CodeAnalyzerBaseReport baseReport, String toReportPath, String toProjectSubDir, GitDiffResults diffResults, CodeAnalyzerNewReport newReport) {
        super()
        this.baseProjectSubDir = baseProjectSubDir
        this.baseReport = baseReport
        this.toReportPath = toReportPath
        this.toProjectSubDir = toProjectSubDir
        this.diffResults = diffResults
        this.newReport = newReport

        this.newViolations = new ArrayList<>()
    }

    /**
     * Handle the run dir
     * @param runDir
     */
    void handleRunDir(String runDir) {
        this.newReport.runDir = runDir
    }

    /**
     * Handle the versions
     * @param versions
     */
    void handleVersions(Map<String, Object> versions) {
        this.newReport.versions = versions
    }

    /**
     * Handle a violation read from the to report.
     * The implementation checks if the violation already
     * exists in the base report. If so, it adds it
     * to the list of new violations.
     * @param toViolation
     * @param toViolationIndex
     */
    void handleViolation(Map<String, Object> toViolation, int toViolationIndex) {
        Output.logDebug("  Handle to violation ${toViolationIndex}")

        String toViolationKey = null
        if ((null == toViolation['locations']) || (0 == toViolation['locations'].size())) {
            //There is no location. Lines and hunks cannot be identified.
            Output.logDebug("    Handle a to violation without a location.")
            toViolationKey = this.getKey(toViolation)
        }
        else {
            String toFileName = (null != toViolation['locations'][0]['file']) ? toViolation['locations'][0]['file'] : null
            if (null == toFileName) {
                Output.logDebug("    Handle a to violation with out a file.")
                toViolationKey = this.getKey(toViolation)
            }
            else {
                Output.logDebug("    Handle a to violation with file name ${toFileName}")

                String toDiffResultFileName = toFileName
                if (null != toProjectSubDir) {
                    toDiffResultFileName = FileTools.joinPath([toProjectSubDir, toFileName])
                }
                toDiffResultFileName = toDiffResultFileName.replaceAll('\\\\', '/')
                Output.logDebug("    Base diff result file name is ${toDiffResultFileName}")

                GitDiffResult diffResult = diffResults.getResult(toDiffResultFileName)
                if (null == diffResult) {
                    //There are no differences, so all file violations
                    //also existed in the base report
                    Output.logDebug("    There are no git differences for ${toDiffResultFileName}, which means the file is unchanged. So all violations for that file already existed in the base report.")
                }
                else {
                    //Find the base file name matching to the to file name.
                    //The names might be different in case a file has been renamed
                    String baseDiffResultFileName = diffResult.baseFileName
                    if (!toDiffResultFileName.equals(baseDiffResultFileName)) {
                        Output.logDebug("    The to file ${toDiffResultFileName} was renamed. The base file name is ${baseDiffResultFileName}.")
                    }

                    //Find all hunks that start inside the lines of the violation
                    List<Hunk> hunksForLines = diffResult.getHunksForLines(toViolation['locations'][0]['startLine'], toViolation['locations'][0]['endLine'])
                    if (0 == hunksForLines.size()) {
                        //No hunks found
                        Output.logDebug("      No change hunks found for lines ${toViolation['locations'][0]['startLine']}-${toViolation['locations'][0]['endLine']}. So all violations for that file already existed in the base report.")
                    }
                    else {
                        Hunk beginHunk = hunksForLines.get(0)
                        Hunk endHunk = hunksForLines.get(hunksForLines.size() - 1)
                        int baseBeginLine = beginHunk.baseBeginLine
                        int baseEndLine = endHunk.baseEndLine
                        Output.logDebug("      For all found hunks, the first matching base line is ${baseBeginLine}, and the last base line is ${baseEndLine}")

                        //Find all violations reported in the base report
                        //for any line starting with baseBeginLine up to including baseEndLine
                        toViolationKey = this.getKey(toViolation, baseDiffResultFileName, baseBeginLine, baseEndLine)
                    }
                }
            }
        }

        if (null != toViolationKey) {
            //If there is a key to verify, check if this key exist in the list of base keys.
            //The key to verify already contains the base file name and lines (if trhere is a location).
            //The remove operation speeds up future checks.
            //It removes the first occurance of the key, which is important in case there are more than
            //one violations for the same engine, rule, file and lines.
            if (this.baseReport.violationKeys.remove(toViolationKey)) {
                Output.logDebug("    A violation with key ${toViolationKey} was found in base. So this to violation already existed in the base report.")
            }
            else {
                Output.logDebug("    No violation with key ${toViolationKey} has been found in base. So this to violation is new.")
                this.newViolations.add(toViolation)
            }
        }
    }

    /**
     * Reads the report and verifies violations
     */
    void verify() {
        this.readReport(this.toReportPath)
        this.newReport.newViolations = this.newViolations
    }
}