package com.sf.asfcitools.codeanalyzer

import com.sf.asfcitools.FileTools
import com.sf.asfcitools.Output
import groovy.json.JsonOutput

/**
 * A Code Analyzer report that exports violations
 * to a new report file and collects some summary
 * values for all violations.
 * Supported export format is right now only CodeClimate.
 * The export file names depend on the report format. For CodeClimate it is "<basename>.codeclimate.json".
 */
class CodeAnalyzerExportReport extends CodeAnalyzerViolationHandlerReport {
    static Map<String, Integer> severityNumbersToCodeClimateSeverities = new LinkedHashMap<>([1: 'blocker',
                                                                                              2: 'critical',
                                                                                              3: 'major',
                                                                                              4: 'minor',
                                                                                              5: 'info'
    ])

    String mainProject
    String reportPath
    Map<String, Integer> violationCounts
    String[] formats = null
    String toReportBasePath = null

    /**
     * @param mainProject
     * @param reportPath
     * @param toReportBasePath required for export, default: no export (null)
     * @param formats default: required for export, no export (null)
     */
    CodeAnalyzerExportReport(String mainProject, String reportPath, String toReportBasePath = null, String formats = null) {
        this.mainProject = mainProject
        this.reportPath = reportPath
        this.toReportBasePath = toReportBasePath
        this.formats = (null != formats) ? formats.split(/\s*[,;]\s*]/) : []

        //Delete previous report files and initialize the new one
        this.formats.each { format ->
            String toReportPath = null
            if ('codeclimate' == format) {
                toReportPath = "${this.toReportBasePath}.codeclimate.json"
            }
            if ( null != toReportPath ) {
                File toReportFile = new File(toReportPath)
                if (toReportFile.exists()) {
                    toReportFile.delete()
                }
                if ('codeclimate' == format) {
                    toReportFile.append("[\n")
                }
            }
        }

        this.violationCounts = new LinkedHashMap<>()
        for (int counter = 0; counter < CodeAnalyzerReport.severityKeys.size(); counter++) {
            this.violationCounts.put(CodeAnalyzerReport.severityKeys.values().getAt(counter), 0)
        }

        this.readReport(reportPath)

        //Finish the to report file
        this.formats.each { format ->
            String toReportPath = null
            if ('codeclimate' == format) {
                toReportPath = "${this.toReportBasePath}.codeclimate.json"
            }
            if (null != toReportPath) {
                File toReportFile = new File(toReportPath)
                if (toReportFile.exists()) {
                    if ('codeclimate' == format) {
                        toReportFile.append("\n]")
                    }
                }
            }
        }
    }

    /**
     * Convert a violation to a CodeClimate violation.
     * For the CodeClimate report file format see https://docs.gitlab.com/ci/testing/code_quality/#code-quality-report-format.
     * @param key
     * @param violation
     * @param violationIndex
     * @return CodeClimate violation
     */
    Map<String, Object> convertViolationToCodeClimate(String key, Map<String, Object> violation, int violationIndex) {
        Map<String, Object> codeClimateViolation = new HashMap<>()

        //description	String	A human-readable description of the code quality violation.
        //check_name	String	A unique name representing the check, or rule, associated with this violation.
        //fingerprint	String	A unique fingerprint to identify this specific code quality violation, such as a hash of its contents.
        //severity	String	The severity of the violation, can be one of info, minor, major, critical, or blocker.
        //location.path	String	The file containing the code quality violation, expressed as a relative path in the repository. Do not prefix with ./.
        //location.lines.begin or location.positions.begin.line	Integer	The line on which the code quality violation occurred.

        codeClimateViolation.put('description', violation['message'])
        codeClimateViolation.put('check_name', "${violation['engine']}-${violation['rule']}")
        codeClimateViolation.put('fingerprint', key.replaceAll('\\\\', '/'))
        codeClimateViolation.put('severity', this.severityNumbersToCodeClimateSeverities.get(violation['severity']))

        //Location and start line can be 0
        if ((null != violation['locations']) &&
            (0 < violation['locations'].size()) &&
            (null != violation['locations'][0]['file']) &&
            (null != violation['locations'][0]['startLine'])) {

            String filePath = violation['locations'][0]['file']
            String startLine = violation['locations'][0]['startLine']

            Map<String, Object> codeClimateLocation = new HashMap<>()
            codeClimateLocation['path'] = "${this.mainProject}/${filePath.replaceAll('\\\\', '/')}"
            Map<String, Object> codeClimateLines = new HashMap<>()
            codeClimateLines['begin'] = Integer.parseInt(startLine)
            codeClimateLocation['lines'] = codeClimateLines

            codeClimateViolation.put('location', codeClimateLocation)

            return codeClimateViolation
        }
        else {
            Output.logDebug("Ignore violation without a file or startline: ${violation.toString()}")
            return null
        }
    }

    /**
     * Exports one violation.
     * @param key
     * @param violation
     * @param violationIndex
     */
    void exportViolation(String key, Map<String, Object> violation, int violationIndex) {
        this.formats.each { format ->
            String violationText = null
            String toReportPath = null

            if ( 'codeclimate' == format ) {
                Map<String, Object> codeClimateViolation = convertViolationToCodeClimate(key, violation, violationIndex)
                if ( null != codeClimateViolation ) {
                    violationText = ''
                    if ( 0 < violationIndex ) {
                        violationText += ","
                    }
                    violationText += JsonOutput.prettyPrint(JsonOutput.toJson(codeClimateViolation))

                }
                toReportPath = "${this.toReportBasePath}.codeclimate.json"
            }

            if ( null != violationText ) {
                File toReportFile = new File(toReportPath)
                toReportFile.append(violationText)
            }
        }
    }

    /**
     * Gets the number of violations of a specific severity
     * @param severityName
     * @return
     */
    int getCountViolationsWithSeverityName(String severityName) {
        String severityKey = CodeAnalyzerReport.severityKeys.get(severityName)
        return this.violationCounts[severityKey]
    }

    /**
     * Gets the number of violations for multiple severities
     * @param severityNames
     * @return
     */
    int getCountViolationsWithSeverityNames(List<String> severityNames) {
        int count = 0
        severityNames.forEach(severityName -> {
            count += this.getCountViolationsWithSeverityName(severityName)
        })
        return count
    }

    /**
     * Gets a map with violations severity names as key and the number
     * of violations as value
     * @return
     */
    Map<String, Integer> getCountViolationsBySeverityNames() {
        Map<String, Integer> violationCounts = new HashMap<>()
        List<String> severityNames = new ArrayList<>()
        severityNames.addAll(CodeAnalyzerReport.severityKeys.keySet())
        severityNames.forEach(severityName -> {
            String severityKey = CodeAnalyzerReport.severityKeys.get(severityName)
            violationCounts.put(severityName, this.violationCounts[severityKey])
        })
        return violationCounts
    }

    /**
     * Determines the highest severity name.
     * @return
     */
    String getHighestSeverityName() {
        List<String> severityKeys = new ArrayList<>()
        severityKeys.addAll(CodeAnalyzerReport.severityKeys.values())
        //Ignore total!
        for (int index = 1; index < CodeAnalyzerReport.severityKeys.size(); index++ ) {
            String severityKey = CodeAnalyzerReport.severityKeys.values().getAt(index)
            String severityName = CodeAnalyzerReport.severityKeys.keySet().getAt(index)
            if ( 0 < this.violationCounts[severityKey] ) {
                return severityName
            }
        }
    }

    /**
     * Handle the violation counts
     * @param violationCounts
     */
    void handleViolationCounts(Map<String, Object> violationCounts){
        violationCounts.each{violationCountKey, violationCountValue ->
            this.violationCounts.put(violationCountKey, violationCountValue)
        }
    }

    /**
     * Handle a violation read from the report.
     * The key for the violation is added to the list of keys for later usage.
     * @param violation
     * @param violationIndex
     */
    void handleViolation(Map<String, Object> violation, int violationIndex) {
        String key = this.getKey(violation)
        this.exportViolation(key, violation, violationIndex)
    }
}