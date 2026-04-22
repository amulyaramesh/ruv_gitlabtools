package com.sf.asfcitools.codeanalyzer

import com.fasterxml.jackson.core.JsonEncoding
import com.fasterxml.jackson.core.JsonGenerator
import com.fasterxml.jackson.databind.ObjectMapper

/**
 * A new Code Analyzer report.
 * It gets some values from the verification report.
 */
class CodeAnalyzerNewReport extends CodeAnalyzerReport {
    String reportPath
    String runDir
    Map<String, Object> versions
    List<Map<String, Object>> newViolations
    Map<String, Integer> violationCounts

    /**
     * @param newReportPath
     */
    CodeAnalyzerNewReport(String newReportPath) {
        this.reportPath = newReportPath
        this.runDir = null
        this.versions = null
        this.newViolations = null
        this.violationCounts = new LinkedHashMap<>()
    }

    /**
     * Based on the list of indexes of new violations in the to report,
     * calculate the violations counts for all severities.
     */
    void calculateViolationsCounts() {
        int total = 0

        for (int counter = 0; counter < CodeAnalyzerReport.severityKeys.size(); counter++) {
            this.violationCounts.put(CodeAnalyzerReport.severityKeys.values().getAt(counter), 0)
        }

        for ( int counter = 0; counter < this.newViolations.size(); counter++) {
            Map<String, Object> newViolation = this.newViolations.get(counter)
            Integer severityNumber = newViolation['severity']
            String severityKey = CodeAnalyzerReport.severityKeys.values().getAt(severityNumber)
            this.violationCounts.put(severityKey, this.violationCounts[severityKey] + 1)
            total++
        }
        this.violationCounts.put('total', total)
    }

    /**
     * Exports violations
     * @param formats
     * @param toReportPath
     * @param newReportPath
     */
    void exportViolations(String formats, String toReportPath, String newReportPath) {
        String[] formatList = formats.split(/\s*[,;]\s*/)
        if (formatList.contains('json')) {
            this.exportViolationsJson(newReportPath)
        }
        if ( formatList.contains('csv') ) {
            this.exportViolationsCSV(newReportPath)
        }
        if ( formatList.contains('html') ) {
            this.exportViolationsHtml(toReportPath, newReportPath)
        }
    }

    /**
     * Exports violations if the format is CSV
     * @param reportPath
     */
    void exportViolationsCSV(String reportPath) {
        System.out.println("Export to ${reportPath}.csv")
        File reportFile = new File(reportPath + '.csv')
        if (reportFile.exists()) {
            reportFile.delete()
        }
        reportFile << '"rule","engine","severity","tags","file","startLine","startColumn","endLine","endColumn","message","resources"\n'
        for ( int counter = 0; counter < this.newViolations.size(); counter++) {
            Map<String, Object> violation = this.newViolations[counter]
            String line = "\"${violation['rule']}\",\"${violation['engine']}\",${violation['severity']},\"${violation['tags'].join(',')}\""
            if ( (null != violation['locations']) && (0 < violation['locations'].size())) {
                Map<String, Object> location = violation['locations'][0]
                line += ",\"${location['file']}\",${location['startLine']},${location['startColumn']}"
                if ( null != location['endLine']) {
                    line += ",${location['endLine']}"
                }
                else {
                    line += ','
                }
                if ( null != location['endColumn']) {
                    line += ",${location['endColumn']}"
                }
                else {
                    line += ','
                }
                line += ",\"${violation['message']}\",\"${violation['resources'].join(',')}\""
            }
            else {
                line += ',,,,,,,'
            }
            line += "\n"
            reportFile << line
        }
    }

    /**
     * Exports violations if the format is html
     * @param toReportPath
     * @param newReportPath
     */
    void exportViolationsHtml(String toReportPath, String newReportPath) {
        System.out.println("Export to ${newReportPath}.html")

        File newReportFile = new File(newReportPath + '.html')
        if ( newReportFile.exists() ) {
            newReportFile.delete()
        }

        File newReportFileJson = new File(newReportPath + '.json')

        //Read the current html file content
        File toReportFile = new File(toReportPath + '.html')
        toReportFile.withReader('UTF-8') { toReader ->
            String toLine
            while ((toLine = toReader.readLine()) != null) {
                if ( toLine.trim().startsWith('const data = {') ) {
                    //Rather than printing this line from to, print the lines from new json,
                    //but skip the line feeds
                    toLine = "const data = "
                    newReportFileJson.withReader('UTF-8') { newReader ->
                        String newLine
                        while ((newLine = newReader.readLine()) != null) {
                            //Skip the line feed
                            toLine += newLine.trim()
                        }
                    }
                }
                newReportFile << "${toLine}\n"
            }
        }
    }

    /**
     * Exports violations if the format is json
     * @param reportPath
     */
    private void exportViolationsJson(String reportPath) {
        System.out.println("Export to ${reportPath}.json")
        this.writeReport(reportPath)
    }

    /**
     * Returns the number of violations.
     * @return
     */
    int getCountViolations() {
        return this.violationCounts['total']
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
     * Returns the number of violations with a specific severity name
     * @param severityName
     * @return
     */
    int getCountViolationsWithSeverityNameOrHigher(String severityName) {
        String severityKey = CodeAnalyzerReport.severityKeys.find { it -> it.key == severityName}.value
        Integer countViolations = 0
        boolean startInclude = false
        List<String> severityKeys = new ArrayList<>()
        severityKeys.addAll(CodeAnalyzerReport.severityKeys.values())
        severityKeys = severityKeys.reverse()
        severityKeys.forEach(key -> {
            if ( 'total' != key) {
                if (key == severityKey) {
                    startInclude = true
                }
                if (true == startInclude) {
                    Integer count = this.getCountViolationsWithSeverityName(key)
                    countViolations += count
                }
            }
        })

        return countViolations
    }

    /**
     * Write the new report as JSON
     * @param reportPath
     */
    private void writeReport(String reportPath) {
        File reportFile = new File(reportPath + '.json')
        if ( reportFile.exists() ) {
            reportFile.delete()
        }
        ObjectMapper mapper = new ObjectMapper()

        try (JsonGenerator generator = mapper.getFactory().createGenerator(reportFile, JsonEncoding.UTF8)) {
            generator.useDefaultPrettyPrinter()

            //Start object
            generator.writeStartObject()

            //Write runDir
            generator.writeStringField("runDir", this.runDir)

            //Write violationCounts object
            generator.writeFieldName("violationCounts")
            generator.writeStartObject()
            generator.writeNumberField("total", this.violationCounts['total'])
            generator.writeNumberField("sev1",  this.violationCounts['sev1'])
            generator.writeNumberField("sev2",  this.violationCounts['sev2'])
            generator.writeNumberField("sev3",  this.violationCounts['sev3'])
            generator.writeNumberField("sev4",  this.violationCounts['sev4'])
            generator.writeNumberField("sev5",  this.violationCounts['sev5'])
            generator.writeEndObject()

            //Write versions object
            generator.writeFieldName("versions")
            generator.writeStartObject()
            this.versions.keySet().forEach(key -> {
                Object value = this.versions.get(key)
                generator.writeStringField(key, value)
            })
            generator.writeEndObject()

            //Write violations object
            generator.writeFieldName("violations")
            generator.writeStartArray()
            for ( int counter = 0; counter < this.newViolations.size(); counter++) {
                Map<String, Object> violation = this.newViolations[counter]
                generator.writeStartObject()
                generator.writeStringField("rule", violation['rule'])
                generator.writeStringField("engine", violation['engine'])
                generator.writeNumberField("severity", violation['severity'])
                generator.writeFieldName("tags")
                generator.writeStartArray()
                violation['tags'].each {tag ->
                    generator.writeString(tag)
                }
                generator.writeEndArray()

                generator.writeNumberField("primaryLocationIndex", violation['primaryLocationIndex'])

                generator.writeFieldName("locations")
                generator.writeStartArray()
                violation['locations'].each{ location ->
                    generator.writeStartObject()
                    generator.writeStringField("file", location['file'])
                    generator.writeNumberField("startLine", location['startLine'])
                    generator.writeNumberField("startColumn", location['startColumn'])
                    if ( null != location['endLine'] ) {
                        generator.writeNumberField("endLine", location['endLine'])
                    }
                    if ( null != location['endColumn'] ) {
                        generator.writeNumberField("endColumn", location['endColumn'])
                    }
                    generator.writeEndObject()
                }
                generator.writeEndArray()

                generator.writeStringField("message", violation['message'])

                generator.writeFieldName("resources")
                generator.writeStartArray()
                violation['resources'].each {resource ->
                    generator.writeString(resource)
                }
                generator.writeEndArray()

                generator.writeEndObject()
            }
            generator.writeEndArray()
            generator.writeEndObject()
        }
        catch (IOException e) {
            throw new RuntimeException(e)
        }
    }
}