package com.sf.asfcitools.codeanalyzer

import groovy.json.JsonParserType
import groovy.json.JsonSlurper

/**
 * A Code Analyzer report containing all information, including all violations.
 */
class CodeAnalyzerFullReport extends CodeAnalyzerReport {
    String reportPath
    Map<String, Object> root

    /**
     * Read the full report and save the result as map.
     * @param reportPath
     */
    CodeAnalyzerFullReport(String reportPath) {
        this.reportPath = reportPath
        this.readReport(reportPath)
    }

    /**
     * Read the report.
     * The whole file is read in one step, including
     * all violations. While this consumes a lot of memory,
     * it is fast. And it is required so later new violations
     * can be checked.
     * @param reportPath
     */
    void readReport(String reportPath) {
        File reportFile = new File(reportPath)
        if (!reportFile.exists()) {
            throw new RuntimeException("Cannot find report in ${reportPath}")
        }

        //Reading huge files in this way and parsing them should be still fast
        JsonSlurper slurper = new JsonSlurper()
        slurper.setType(JsonParserType.CHARACTER_SOURCE)
        this.root = slurper.parse(reportFile)
    }
}