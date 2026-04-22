package com.sf.asfcitools.codeanalyzer

import com.sf.asfcitools.Output

/**
 * A Code Analyzer report class that iterates over all base violations
 * and adds a string representation for a violation to a list of violation keys.
 * The keys are later used by the verification report.
 * It is a list of keys, at it can happen that there are more than one violations
 * for the same engine, rule, file and lines.
 */
class CodeAnalyzerBaseReport extends CodeAnalyzerViolationHandlerReport {
    String reportPath
    List<String> violationKeys

    CodeAnalyzerBaseReport(String reportPath) {
        super()
        this.reportPath = reportPath
        this.violationKeys = new ArrayList<>()
        readReport(reportPath)
    }

    /**
     * Handle a violation read from the report.
     * The key for the violation is added to the list of keys for later usage.
     * @param violation
     * @param violationIndex
     */
    void handleViolation(Map<String, Object> violation, int violationIndex) {
        String key = this.getKey(violation)
        Output.logDebug("Add base violation key ${key} to list of keys.")
        this.violationKeys.add(key)
    }
}