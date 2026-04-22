package com.sf.asfcitools.codeanalyzer

import com.fasterxml.jackson.core.JsonFactory
import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.core.JsonToken
import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper

/**
 * A Code Analyzer report class that is able to handle single violations
 * read from a report.
 * The report is read using the streaming API to save memory.
 */
abstract class CodeAnalyzerViolationHandlerReport {

    /**
     */
    CodeAnalyzerViolationHandlerReport() {
        super()
    }

    /**
     * Creates a key that is used to identify same violations.
     * The key only contains the rule and engine, as well as (if available) the file, start line end endline.
     * @param violation
     * @param file
     * @param startLine
     * @param endLine
     * @return
     */
    String getKey(Map<String, Object> violation, String file = null, Integer startLine = null, Integer endLine = null) {
        String file_
        if (null != file) {
            file_ = file
        }
        else
        if ((null != violation['locations']) && (0 < violation['locations'].size()) && (null != violation['locations'][0]['file'])) {
            file_ = violation['locations'][0]['file']
        }
        else {
            file_ = ''
        }

        String startLine_
        if (null != startLine) {
            startLine_ = startLine.toString()
        }
        else
        if ((null != violation['locations']) && (0 < violation['locations'].size()) && (null != violation['locations'][0]['startLine'])) {
            startLine_ = violation['locations'][0]['startLine']
        }
        else {
            startLine_ = ''
        }

        String endLine_
        if (null != endLine) {
            endLine_ = endLine.toString()
        }
        else
        if ((null != violation['locations']) && (0 < violation['locations'].size()) && (null != violation['locations'][0]['endLine'])) {
            endLine_ = violation['locations'][0]['endLine']
        }
        else {
            endLine_ = ''
        }

        String key = "${violation['rule']},${violation['engine']},${file_},${startLine_},${endLine_}"
        return key
    }

    /**
     * Handle the run dir
     * @param runDir
     */
    void handleRunDir(String runDir) {}

    /**
     * Handle the violation counts
     * @param violationCounts
     */
    void handleViolationCounts(Map<String, Object> violationCounts){}

    /**
     * Handle the versions
     * @param versions
     */
    void handleVersions(Map<String, Object> versions) {}

    /**
     * Handle a violation read from the report.
     * @param violation
     * @param violationIndex
     */
    void handleViolation(Map<String, Object> violation, int index){}

    /**
     * Read the report.
     * Except the violations, all other nodes are ignored.
     * Violations are read as maps to save the serialization time.
     * @param reportPath
     */
    void readReport(String reportPath) {
        TypeReference<Map<String, Object>> typeRef = new TypeReference<HashMap<String, Object>>() {}
        JsonFactory factory = new JsonFactory()
        File reportFile = new File(reportPath)
        Reader reader = reportFile.newReader('UTF-8')
        try (JsonParser parser = factory.createParser(reader)) {
            ObjectMapper objectMapper = new ObjectMapper()
            parser.setCodec(objectMapper)
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String fieldName = parser.currentName()
                if ("runDir".equals(fieldName)) {
                    //Next token is the value
                    parser.nextToken()
                    //Next token is the value
                    this.handleRunDir(parser.getText())
                }
                else
                if ("violationCounts".equals(fieldName)) {
                    //Next token is the object with violation counts
                    parser.nextToken()
                    //Read the violation counts object
                    //ViolationCounts violationCounts = new ViolationCounts()
                    //while (parser.nextToken() != JsonToken.END_OBJECT) {
                    //    String violationCountFieldName = parser.currentName()
                    //    //Set violations counts
                    //    parser.nextToken()
                    //    violationCounts.setCount(violationCountFieldName, parser.getIntValue())
                    //}
                    Map<String, Object> violationCounts = parser.readValueAs(typeRef)
                    this.handleViolationCounts(violationCounts)
                }
                else
                if ("versions".equals(fieldName)) {
                    //Next token is the object with versions
                    parser.nextToken()
                    //Read the version object
                    //while (parser.nextToken() != JsonToken.END_OBJECT) {
                    //    String versionFieldName = parser.currentName()
                    //    //Set version values
                    //    parser.nextToken()
                    //    if ("code-analyzer".equals(fieldName)) {
                    //        //Next token is the value
                    //        versions.setCodeAnalyzer(parser.getText())
                    //    }
                    //    else
                    //    if ("pmd".equals(fieldName)) {
                    //        //Next token is the value
                    //        versions.setPmd(parser.getText())
                    //    }
                    //}
                    Map<String, Object> versions = parser.readValueAs(typeRef)
                    this.handleVersions(versions)
                }
                else
                if ("violations".equals(fieldName)) {
                    //Next token is [
                    parser.nextToken()
                    //Read the violation list
                    int counter = 0
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        //Next token is the violation object
                        parser.nextToken()
                        //Read the violations list
                        //Violation violation = new Violation()
                        //while (parser.nextToken() != JsonToken.END_OBJECT) {
                        //    if ("rule".equals(fieldName)) {
                        //        //Next token is the value
                        //        parser.nextToken()
                        //        //Set the value
                        //        violation.setRule(parser.getText())
                        //    }
                        //    else
                        //    if ("engine".equals(fieldName)) {
                        //        //Next token is the value
                        //        parser.nextToken()
                        //        //Set the value
                        //        violation.setEngine(parser.getText())
                        //    }
                        //    else
                        //    if ("tags".equals(fieldName)) {
                        //        //Next token is [
                        //        parser.nextToken()
                        //        //Read the tag list
                        //        List<String> tags = new ArrayList<>()
                        //        while (parser.nextToken() != JsonToken.END_ARRAY) {
                        //            //Next token is the value
                        //            parser.nextToken()
                        //            //Set the value
                        //            tags.add(parser.getText())
                        //        }
                        //        violation.setTags(tags)
                        //    }
                        //    else
                        //    if ("primaryLocationIndex".equals(fieldName)) {
                        //        //Next token is the value
                        //        parser.nextToken()
                        //        //Set the value
                        //        violation.setPrimaryLocationIndex(parser.getIntValue())
                        //    }
                        //    else
                        //    if ("locations".equals(fieldName)) {
                        //        //Next token is [
                        //        parser.nextToken()
                        //        //Read the location list
                        //        List<Location> locations = new ArrayList<>()
                        //        while (parser.nextToken() != JsonToken.END_ARRAY) {
                        //            //Next token is the location object
                        //            parser.nextToken()
                        //            //Read the location object
                        //            Location location = new Location()
                        //            while (parser.nextToken() != JsonToken.END_OBJECT) {
                        //                if ("file".equals(fieldName)) {
                        //                    //Next token is the value
                        //                    parser.nextToken()
                        //                    //Set the value
                        //                    location.setFile(parser.getText())
                        //                }
                        //                else
                        //                if ("startLine".equals(fieldName)) {
                        //                    //Next token is the value
                        //                    parser.nextToken()
                        //                    //Set the value
                        //                    location.setStartLine(parser.getIntValue())
                        //                }
                        //                else
                        //                if ("startColumn".equals(fieldName)) {
                        //                    //Next token is the value
                        //                    parser.nextToken()
                        //                    //Set the value
                        //                    location.setStartColumn(parser.getIntValue())
                        //                }
                        //                else
                        //                if ("endLine".equals(fieldName)) {
                        //                    //Next token is the value
                        //                    parser.nextToken()
                        //                    //Set the value
                        //                    location.setEndLine(parser.getIntValue())
                        //                }
                        //                else
                        //                if ("endColumn".equals(fieldName)) {
                        //                    //Next token is the value
                        //                    parser.nextToken()
                        //                    //Set the value
                        //                    location.setEndColumn(parser.getIntValue())
                        //                }
                        //            }
                        //            locations.add(location)
                        //        }
                        //        violation.setLocations(locations)
                        //    }
                        //    else
                        //    if ("message".equals(fieldName)) {
                        //        //Next token is the value
                        //        parser.nextToken()
                        //        //Set the value
                        //        violation.setMessage(parser.getText())
                        //    }
                        //    else
                        //    if ("resources".equals(fieldName)) {
                        //        //Next token is [
                        //        parser.nextToken()
                        //        //Read the resources list
                        //        List<String> resources = new ArrayList<>()
                        //        while (parser.nextToken() != JsonToken.END_ARRAY) {
                        //            //Next token is the value
                        //            parser.nextToken()
                        //            //Set the value
                        //            resources.add(parser.getText())
                        //        }
                        //        violation.setResources(resources)
                        //    }
                        //}
                        //this.violationHandler.handleViolation(violation)
                        Map<String, Object> violation = parser.readValueAs(typeRef)
                        this.handleViolation(violation, counter)
                        counter++
                    }
                }
            }
        }
        catch (IOException e) {
            throw new RuntimeException(e)
        }
    }
}