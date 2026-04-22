package com.sf.asfcitools.codeanalyzer

import groovy.yaml.YamlBuilder
import groovy.yaml.YamlSlurper

import java.util.regex.Matcher
import java.util.regex.Pattern

import com.sf.asfcitools.ExecuteCommand
import com.sf.asfcitools.FileTools
import com.sf.asfcitools.Git
import com.sf.asfcitools.GitDiffResults
import com.sf.asfcitools.Output
import com.sf.asfcitools.SfdxCLI

/**
 * The Code Analyzer uses three sets of rules:
 * - A default rule set which is used when initializing the configuration file
 * - A rule set in the configuration file
 * - Custom rule sets
 */
class CodeAnalyzer {
    /**
     * Runs a code analyze.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param runDir
     * @param scanLevel
     * @param configFilePath
     * @param analyzeDirs
     */
    static void analyze(ciConfig, jobConfig, Map<String, String> env, String baseDir, String runDir, String scanLevel, String configFilePath, List<String> analyzeDirs) {
        String[] command = [jobConfig['SFDX_COMMAND'],
                            'code-analyzer',
                            'run',
                            '--config-file',
                            configFilePath,
                            '--view',
                            'table',
                            '--output-file',
                            FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.json']),
                            '--output-file',
                            FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.csv']),
                            '--output-file',
                            FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer.html'])
        ]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        analyzeDirs.forEach { dir ->
            if (new File(dir).exists()) {
                commandList.add('--workspace')
                commandList.add(dir)
            }
        }

        String level = ('full' == scanLevel.toLowerCase()) ? scanLevel.toLowerCase() : ('pr' == scanLevel.toLowerCase()) ? scanLevel.toLowerCase() : 'full'
        String ruleSelectors = null
        if ( null != ciConfig['codeanalyzer'] ) {
            ruleSelectors = ciConfig['codeanalyzer']["ruleselectors_${level}"]
        }
        else {
            ruleSelectors = "Recommended"
        }
        SfdxCLI.addMultipleFlags(commandList, '--rule-selector', ruleSelectors)

        //Do not fail in case there is no severity threshold
        String severityThreshold = (null != ciConfig['codeanalyzer']) ? ciConfig['codeanalyzer']["severity-threshold_${level}"] : null
        if ( null != severityThreshold ) {
            commandList.add('--severity-threshold')
            commandList.add(severityThreshold)
        }

        List<Object> result = ExecuteCommand.execCommand(runDir, commandList, env)
        String stdout = result[1]
        if ( null != stdout ) {
            File file = new File(FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer-stdout.txt']))
            if (file.exists()) {
                file.delete()
            }
            file << stdout
        }
        String stderr = result[2]
        if ( null != stderr ) {
            File file = new File(FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer-stderr.txt']))
            if (file.exists()) {
                file.delete()
            }
            file << stderr
        }
        Integer rc = result[0]
        if (rc != 0) {
            //A severity threshold has been specified, and there are violations
            //with that or an higher threshold.
            throw new RuntimeException("Error: Code-Analyzer could not succesfully analyze using configuration file ${configFilePath}. The return code is ${rc}. For details check the Code Analyzer report files.")
        }
    }

    /**
     * Checks if there are violations with a configured severity or higher.
     * In case handling of new violations is not configured, it checks
     * normal Code Analyzer results, otherwise it checks new Code Analyzer results.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param configBranch
     */
    static Boolean checkNumberOfViolations(ciConfig, jobConfig, Map<String, String> env, String configBranch) {
        Boolean result = null
        String failingSeverityName = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['codeanalyzer-failingseverity']
        Integer maxViolations = ciConfig['repkeys'][env.SRC_REP_KEY]['branches'][configBranch]['compliance']['codeanalyzer-maxviolations']
        if ( (null != failingSeverityName) && (null != maxViolations) ) {
            boolean handleNewViolations = ( (null != ciConfig['codeanalyzer']['handlenewviolations']) && (true == ciConfig['codeanalyzer']['handlenewviolations']) ) ? true : false
            String messagePart = (! handleNewViolations) ? '' : 'new '
            Map<String, Integer> countSeverityViolations = (! handleNewViolations) ? jobConfig['CODEANALYZERRESULTS'] : jobConfig['CODEANALYZERNEWRESULTS']
            if ( null != countSeverityViolations ) {
                Integer countViolations = 0
                boolean startInclude = false
                List<String> severityNames = new ArrayList<>()
                severityNames.addAll(CodeAnalyzerReport.severityKeys.keySet())
                severityNames = severityNames.reverse()
                severityNames.forEach(severityName -> {
                    if ( severityName == failingSeverityName )   {
                        startInclude = true
                    }
                    if ( ('Total' != severityName) && (true == startInclude) ) {
                        Integer count = (Integer) countSeverityViolations[severityName]
                        countViolations += count
                    }
                })
                maxViolations = (null != maxViolations) ? maxViolations : 5
                if ( countViolations > maxViolations ) {
                    String message = "Code Analyzer found ${countViolations} ${messagePart}violations with severity ${failingSeverityName} or higher. To successfully merge, no more than ${maxViolations} violations are allowed. Consider please to fix first the violations."
                    Output.logWarn("Warning: ${message}")
                    result = false
                }
                else {
                    result = true
                    Output.logSuccess("The number of ${messagePart}PMD violations with severity '${failingSeverityName}' or higher is less than or equal to the maximum number of ${maxViolations}")
                }
                if ( null != result) {
                    Map<String, String> failingTestsDetails = new HashMap<>()
                    failingTestsDetails.put('violations', countViolations.toString())
                    failingTestsDetails.put('failingSeverity', failingSeverityName)
                    failingTestsDetails.put('maxViolations', maxViolations.toString())
                    String notificationKey = (result) ? 'FAILINGCODEANALYZERVIOLATIONSsuccess' : 'FAILINGCODEANALYZERVIOLATIONSfailed'
                    jobConfig[notificationKey] = failingTestsDetails
                }
            }
            else {
                Output.logWarn("Warning: Could not find ${messagePart}Code Analyzer results to verify if additional approvals are required.")
            }
        }
        return result
    }

    /**
     * Extracts violations found in a to Code Analyzer report compared with a base Code Analyzer report.
     * Despite the to report should be smaller than the base report, the to report is completely read,
     * while the base violations are iterated.
     * The json of the reports are read because this should be faster than reading the XML report.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param runDir
     * @param scanLevel
     * @param baseReportPath
     * @param baseProjectSubDir
     * @param toReportPath without extension!
     * @param toProjectSubDir
     * @param newReportPath without extension!
     * @param versionRange
     * @param formats
     * @return new violation counts mapped to severity names
     */
    static Map<String, Integer> extractNew(ciConfig, jobConfig, Map<String, String> env, String baseDir, String runDir, String scanLevel, String baseReportPath, String baseProjectSubDir, String toReportPath, String toProjectSubDir, String newReportPath, String versionRange, String formats) {
        String gitDiffResultFileName = FileTools.joinPath([env.ABSTEMPDIR, 'gitdiff.txt'])
        System.out.println("Export git differences of ${baseDir} in version range ${versionRange} and store result to ${gitDiffResultFileName}")
        Git.exportModifiedFiles(baseDir, env, versionRange, gitDiffResultFileName)

        System.out.println("Parse git differences result in ${gitDiffResultFileName}")
        GitDiffResults diffResults = new GitDiffResults(gitDiffResultFileName)

        System.out.println("Read the base report from ${baseReportPath} and build a cache of violation keys")
        if ( null != baseProjectSubDir ) {
            baseProjectSubDir = baseProjectSubDir.replaceAll('\\\\', '/')
        }
        if ( null != toProjectSubDir ) {
            toProjectSubDir = toProjectSubDir.replaceAll('\\\\', '/')
        }
        //The to report is expected to be smaller than the base report.
        CodeAnalyzerBaseReport baseReport = new CodeAnalyzerBaseReport(baseReportPath)

        System.out.println("Read the to report from ${toReportPath}.json and new violations by checking that they do not exist in the key cache build from base violations")
        CodeAnalyzerNewReport newReport = new CodeAnalyzerNewReport(newReportPath)
        CodeAnalyzerToReport toReport = new CodeAnalyzerToReport(baseProjectSubDir, baseReport, "${toReportPath}.json", toProjectSubDir, diffResults, newReport)
        toReport.verify()
        Map<String, Integer> violationCounts = newReport.calculateViolationsCounts()

        System.out.println("Export new violations to ${newReportPath}")
        newReport.exportViolations(formats, toReportPath, newReportPath)

        String level = ('full' == scanLevel.toLowerCase()) ? scanLevel.toLowerCase() : ('pr' == scanLevel.toLowerCase()) ? scanLevel.toLowerCase() : 'full'

        //Check the remaining violations
        if ( 0 < newReport.getCountViolations() ) {
            if ( (null != ciConfig['codeanalyzer']) &&
                 (null != ciConfig['codeanalyzer']["severity-threshold-new_${level}"]) ) {
                String severityName = ciConfig['codeanalyzer']["severity-threshold-new_${level}"]
                int count = newReport.getCountViolationsWithSeverityNameOrHigher(severityName)

                if (0 < count) {
                    throw new RuntimeException("Error: Code Analyzer found violations! The highest severity (lowest value) is ${severityName}. For details check the Code Analyzer report files.")
                }
            }
        }

        return violationCounts
    }

    /**
     * Generates a new config file based on a template.
     * The new config file while have the correct PMD classpath and rule sets, as well as
     * include custom rules with their priorities.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param pmdCustomDir
     * @param templateConfigFilePath
     * @param toFilePath
     */
    static void updateClassPathAndRuleSetsInConfigFile(ciConfig, jobConfig, Map<String, String> env, String baseDir, String pmdCustomDir, String templateFilePath, String toFilePath) {

        /*
        //The following code works, but ends in many formatting changes in the new
        //yaml file. Because this it is not used.
        Object yaml = readYaml(templateFilePath)

        if ( (null != yaml) &&
             (null != yaml['engines']) &&
             (null != yaml['engines']['pmd']) &&
             (null != yaml['engines']['pmd']['java_classpath_entries'])) {
            //Get new value from ciconfig
            String newValue = ciConfig['codeanalyzer']['classpath']
            if ( null != newValue ) {
                List<String> newValues = newValue.split(/[\s*[;,]\s*]/)
                yaml['engines']['pmd']['java_classpath_entries'] = newValues
            }
        }
        if ( (null != yaml) &&
             (null != yaml['engines']) &&
             (null != yaml['engines']['pmd']) &&
             (null != yaml['engines']['pmd']['custom_rulesets'])) {
            //Get new value from ciconfig
            String newValue = ciConfig['codeanalyzer']['rulesets']
            if ( null != newValue ) {
                List<String> newValues = newValue.split(/[\s*[;,]\s*]/)
                yaml['engines']['pmd']['custom_rulesets'] = newValues
            }
        }

        writeYaml(toFilePath, yaml)
        */

        //Read the yaml file
        File templaceFile = new File(templateFilePath)
        if ( (!templaceFile.exists()) || (!templaceFile.isFile()) ) {
            throw new RuntimeException("Could not find Code Analyzer template file ${templateFilePath}")
        }
        String template = templaceFile.text

        //Replace the classpath and rule set
        String classPath = (null != ciConfig['codeanalyzer']) ? ciConfig['codeanalyzer']['classpath'] : null
        if ( null != classPath ) {
            List<String> classPaths = new ArrayList<>()
            String[] pathes = classPath.split(/[\s*[;,]\s*]/)
            for ( int i = 0; i < pathes.length; i++) {
                String path = pathes[i]
                String value = FileTools.joinPath([pmdCustomDir, path])
                if ( ExecuteCommand.isUnix() ) {
                    value = value.replaceAll('\\\\', '/')
                }
                else {
                    value = value.replaceAll('/', '\\\\')
                    value = value.replaceAll('\\\\', '\\\\\\\\')
                }
                classPaths.add(value)
            }
            template = replaceListEntry('java_classpath_entries', classPaths.join(','), template)
        }

        String ruleSet = (null != ciConfig['codeanalyzer']) ? ciConfig['codeanalyzer']['rulesets'] : null
        if ( null != ruleSet ) {
            List<String> ruleSets = new ArrayList<>()
            String[] rules = ruleSet.split(/[\s*[;,]\s*]/)
            for ( int i = 0; i < rules.length; i++) {
                String path = rules[i]
                String value = FileTools.joinPath([pmdCustomDir, path])
                if ( ExecuteCommand.isUnix() ) {
                    value = value.replaceAll('\\\\', '/')
                }
                else {
                    value = value.replaceAll('/', '\\\\')
                    value = value.replaceAll('\\\\', '\\\\\\\\')
                }
                ruleSets.add(value)
            }
            template = replaceListEntry('custom_rulesets', ruleSets.join(','), template)
        }

        template = replaceSingleEntry('log_folder', env.ABSTEMPDIR.replaceAll('\\\\', '/'), template)

        //Write file
        File toFile = new File(toFilePath)
        if ( toFile.exists() ) {
            toFile.delete()
        }

        toFile << template
    }

    /**
     * Checks results stored in job config for violations with a severity equals to or higher than a specific value.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param handleNewViolations
     */
    static void failForViolationsEqualsOrHigherThan(ciConfig, jobConfig, Map<String, String> env, boolean handleNewViolations) {
        String failingSeverityName = ((null != ciConfig['codeanalyzer']) && (null != ciConfig['codeanalyzer']['failingseverity'])) ? ciConfig['codeanalyzer']['failingseverity']: "Moderate"

        String messagePart = (! handleNewViolations) ? '' : 'new '
        Map<String, Integer> results = (! handleNewViolations) ? jobConfig['CODEANALYZERRESULTS'] : jobConfig['CODEANALYZERNEWRESULTS']
        if ( null != results ) {
            Integer countViolations = 0
            boolean startInclude = false
            List<String> severityNames = new ArrayList<>()
            severityNames.addAll(CodeAnalyzerReport.severityKeys.keySet())
            severityNames = severityNames.reverse()
            severityNames.forEach(severityName -> {
                if ( severityName == failingSeverityName )   {
                    startInclude = true
                }
                if ( ('Total' != severityName) && (true == startInclude) ) {
                    Integer count = (Integer) results[severityName]
                    countViolations += count
                }
            })

            if ( 0 < countViolations ){
                throw new RuntimeException("Code Analyzer found ${messagePart}violations which are higher than or equal to severity ${failingSeverityName}.")
            }
        }
        else {
            Output.logWarn("Warning: Could not find ${messagePart}Code Analyzer results to verify if there are violations with an equal or higher severity than ${failingSeverityName}.")
        }
    }

    /**
     * Prints all rules that will be used by a scan.
     * The command can only export rules into a json file (while also providing a summary to STDOUT),
     * or all to STDOUT.
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param runDir
     * @param scanLevel
     * @param configFilePath
     * @param analyzeDirs
     */
    static void printRules(ciConfig, jobConfig, Map<String, String> env, String baseDir, String runDir, String scanLevel, String configFilePath, List<String> analyzeDirs) {
        String[] command = [jobConfig['SFDX_COMMAND'],
                            'code-analyzer',
                            'rules',
                            '--config-file',
                            configFilePath,
                            //'--output-file',
                            //FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer-rules.xml']),
                            //'--output-file',
                            //FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer-rules.json']),
                            //'--output-file',
                            //FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer-rules.csv']),
                            //'--output-file',
                            //FileTools.joinPath([env.ABSTEMPDIR, 'code-analyzer-rules.html'])
                            ]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        analyzeDirs.forEach(dir -> {
            if (new File(dir).exists()) {
                commandList.add('--workspace')
                commandList.add(dir)
            }
        })

        String level = ('full' == scanLevel.toLowerCase()) ? scanLevel.toLowerCase() : ('pr' == scanLevel.toLowerCase()) ? scanLevel.toLowerCase() : 'full'
        String ruleSelectors = null
        if ( null != ciConfig['codeanalyzer'] ) {
            ruleSelectors = ciConfig['codeanalyzer']["ruleselectors_${level}"]
        }
        else {
            ruleSelectors = "Recommended"
        }
        SfdxCLI.addMultipleFlags(commandList, '--rule-selector', ruleSelectors)

        int rc = ExecuteCommand.execCommandReturnExitCode(runDir, commandList, env)
        if (rc != 0) {
            throw new RuntimeException("Error: Code-Analyzer could not print rules while using configuration file ${configFilePath} and rule selectors ${ruleSelectors}: ${rc}.")
        }
    }

    /**
     * Creates a new config file with custom rules and severities.
     * This command works only if the template file does not yet contain
     * our custom rules. If they are there, there tags and severity wins.
     * Because this they are "removed" by renaming the first pmd: string.
     * When the configuration file is re-created, the custom rules win,
     * and we get the tags.
     * To also get our priorities mapped to the severity, the code change
     * mentioned in https://github.com/forcedotcom/sfdx-code-analyzer-vscode/issues/233
     * must be applied. The path to the file to patch in the local file system
     * would be C:\Users\...\AppData\Local\sf\node_modules\@salesforce\plugin-code-analyzer\node_modules\@salesforce\code-analyzer-pmd-engine\dist\pmd-engine.js
     * Otherwise we do not get our priorities.
     * Please note that PMD priorities are mapped to Code Analyzer severities
     * as mentioned here: https://developer.salesforce.com/docs/platform/salesforce-code-analyzer/guide/faq.html
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param runDir
     * @param scanLevel
     * @param filePath
     * @param analyzeDirs
     */
    static void updateTagsInConfigFile(ciConfig, jobConfig, Map<String, String> env, String baseDir, String runDir, String scanLevel, String templateFilePath, String toFilePath, List<String> analyzeDirs) {
        //Rename the PMD rules section so new entries are created
        File templaceFile = new File(templateFilePath)
        if ((!templaceFile.exists()) || (!templaceFile.isFile())) {
            throw new RuntimeException("Could not find Code Analyzer template file ${templateFilePath}")
        }
        String template = templaceFile.text
        //[^\S\r\n] means any white spaces incl. tabs but no line feeds
        template = template.replaceFirst(/([^\S\r\n]*)pmd:/, '$1pmd__:')
        templaceFile.delete()
        templaceFile << template

        File toFile = new File(toFilePath)
        if (toFile.exists()) {
            toFile.delete()
        }

        String classPath = (null != ciConfig['codeanalyzer']) ? ciConfig['codeanalyzer']['classpath'] : null
        String ruleSet = (null != ciConfig['codeanalyzer']) ? ciConfig['codeanalyzer']['rulesets'] : null
        if ( (null != classPath) || (null != ruleSet) ) {
            //Tags in configuration file must be updated as there a custom
            //classpath or rule set has been specified.

            //Re-run the config command to get custom rules including tags and severities
            //code-analyzer config --output-file code-analyzer2.yml
            String[] command = [jobConfig['SFDX_COMMAND'],
                                'code-analyzer',
                                'config',
                                '--config-file',
                                templateFilePath,
                                '--output-file',
                                toFilePath]

            List<String> commandList = new ArrayList<String>(Arrays.asList(command))

            //Scanning a complete package directory with a lot of components
            //fails with an error that too many files are opened.
            //See https://github.com/forcedotcom/sfdx-scanner/issues/1791
            //As workaround, skip the workspace and create a less optimal config file.
            //analyzeDirs.forEach(dir -> {
            //    if (new File(dir).exists()) {
            //        commandList.add('--workspace')
            //        commandList.add(dir)
            //    }
            //})

            String level = ('full' == scanLevel.toLowerCase()) ? scanLevel.toLowerCase() : ('pr' == scanLevel.toLowerCase()) ? scanLevel.toLowerCase() : 'full'
            String ruleSelectors = null
            if ( null != ciConfig['codeanalyzer'] ) {
                ruleSelectors = ciConfig['codeanalyzer']["ruleselectors_${level}"]
            }
            else {
                ruleSelectors = "Recommended"
            }
            SfdxCLI.addMultipleFlags(commandList, '--rule-selector', ruleSelectors)

            int rc = ExecuteCommand.execCommandReturnExitCode(runDir, commandList, env)
            if (rc != 0) {
                throw new RuntimeException("Error: Code-Analyzer could not create the updated configuration file from template ${templateFilePath} to ${toFilePath} to get latest rules with their priorities assigned to tags.")
            }
        }
        else {
            //No custom classpath or rule set. Save the effort to update the
            //configration file.
            toFile << template
        }
    }

    /**
     * Read a yaml file
     * @param filePath
     * @return
     */
    static private Object readYaml(String filePath) {
        File file = new File(filePath)
        if ( file.exists() && file.isFile() ) {
            YamlSlurper slurper = new YamlSlurper()
            Object yaml = slurper.parse(file)
            return yaml
        }
        return null
    }

    /**
     * Replace a key in the yaml file with other values.
     * Tested only for list values.
     * @param key
     * @param value
     * @param text
     * @return
     */
    static private String replaceListEntry(String key, String value, String text) {
        if ( null != value ) {
            List<String> values = value.split(/[\s*[;,]\s*]/)
            //[^\S\r\n] means any white spaces incl. tabs but no line feeds
            Pattern pattern = Pattern.compile('\\r?\\n([^\\S\\r\\n]*?)' + key + ':.*?\\r?\\n\\s*\\r?\\n', Pattern.DOTALL)
            Matcher matcher = text =~ pattern
            if (true == matcher.find()) {
                String indentation = matcher.group(1)
                String newEntry = "\n${indentation}${key}:\n"
                values.forEach(value_ -> {
                    newEntry += "${indentation}  - ${value_}\n"
                })
                newEntry += "\n"
                text = matcher.replaceFirst(newEntry)
            }
        }
        return text
    }

    /**
     * Replace a key in the yaml file with other values.
     * Tested only for list values.
     * @param key
     * @param value
     * @param text
     * @return
     */
    static private String replaceSingleEntry(String key, String value, String text) {
        if ( null != value ) {
            List<String> values = value.split(/[\s*[;,]\s*]/)
            //[^\S\r\n] means any white spaces incl. tabs but no line feeds
            Pattern pattern = Pattern.compile('\\r?\\n([^\\S\\r\\n]*?)' + key + ':.*?\\r?\\n\\s*\\r?\\n', Pattern.DOTALL)
            Matcher matcher = text =~ pattern
            if (true == matcher.find()) {
                String indentation = matcher.group(1)
                String newEntry = "\n${indentation}${key}: ${value}\n"
                newEntry += "\n"
                text = matcher.replaceFirst(newEntry)
            }
        }
        return text
    }

    /**
     * Writing a yaml file.
     * Attention: this might end in a lot of changes inside the yaml file:
     * - Comments are removed
     * - Indentation is changed
     * - Double quotes around text might be replaced with single quotes: (eslint: "@lwc/lwc-platform/no-aura":...) --> (eslint: '@lwc/lwc-platform/no-aura':...)
     * - Text in lists is wrapped with double quotes: - .html --> - ".html"
     * @param filePath
     * @param yaml
     */
    static private void writeYaml(String filePath, Object yaml) {
        File file = new File(filePath)
        if ( file.exists() ) {
            file.delete()
        }

        //file << yaml.toString()

        Object yamlBuilder = new YamlBuilder()
        //yamlBuilder.content = yaml
        yamlBuilder(yaml)

        file << yamlBuilder.toString()
    }
}



