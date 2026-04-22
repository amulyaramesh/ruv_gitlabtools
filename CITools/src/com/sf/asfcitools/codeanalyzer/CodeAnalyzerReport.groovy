package com.sf.asfcitools.codeanalyzer

/**
 * A base class for Code Analyzer reports.
 * Handling of Code Analyzer reports is based on JSON files, as it is expected that JSONs are
 * smaller than XML.
 */
class CodeAnalyzerReport {
    /**
     * Map of severity names to severity numbers
     */
    static Map<String, Integer> severityNumbers = new LinkedHashMap<>(['Total'   : 0,
                                                                       'Critical': 1,
                                                                       'High'    : 2,
                                                                       'Moderate': 3,
                                                                       'Low'     : 4,
                                                                       'Info'    : 5
    ])

    /**
     * Map of severity names to severity keys (like 'total' and 'sev1' to 'sev5')
     */
    static Map<String, String> severityKeys = new LinkedHashMap<>()
    static {
        severityNumbers.keySet().forEach(severityName -> {
            String severityKey = ('Total' == severityName) ? 'total' : "sev${severityNumbers.get(severityName).toString()}"
            severityKeys.put(severityName, severityKey)
        })
    }
}