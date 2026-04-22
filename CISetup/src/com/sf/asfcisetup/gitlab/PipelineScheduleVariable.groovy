package com.sf.asfcisetup.gitlab

class PipelineScheduleVariable {
    static String getCreatePipelineScheduleVariableJson(String expectedVariableKey, Map<String, Object> expectedVariable) {
        String json = """{
"key": "${expectedVariableKey}",
"value": "${expectedVariable['value']}",
"variable_type": "${expectedVariable['type']}"
}"""

        return json
    }

    String key
    String type
    String value
    Boolean raw

    PipelineScheduleVariable(String key, String type, String value, Boolean raw) {
        this.key = key
        this.type = type
        this.value = value
        this.raw = raw
    }

    PipelineScheduleVariable(PipelineScheduleVariable toClone) {
        this(toClone.key, toClone.type, toClone.value, toClone.raw)
    }

    PipelineScheduleVariable(Object responseJson) {
        this(responseJson['key'], responseJson['variable_type'], responseJson['value'], responseJson['raw'])
    }

    PipelineScheduleVariable getUpdatedPipelineScheduleVariable(String expectedVariableKey, Map<String, Object> expectedVariable) {
        PipelineScheduleVariable updatedVariable = new PipelineScheduleVariable(this)
        boolean different = false

        if ( this.key != expectedVariableKey ) {
            updatedVariable.key = expectedVariableKey
            different = true
        }
        if ( this.type != expectedVariable['type'] ) {
            updatedVariable.type = expectedVariable['type']
            different = true
        }
        if ( this.value != expectedVariable['value'] ) {
            updatedVariable.value = expectedVariable['value']
            different = true
        }
        if ( this.raw != expectedVariable['raw'] ) {
            updatedVariable.raw = expectedVariable['raw']
            different = true
        }

        return (different) ? updatedVariable : null
    }

    String getUpdatePipelineScheduleVariableJson(PipelineScheduleVariable updatedVariable) {
        String json = ''
        if ( this.key != updatedVariable.key ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"key\": \"${updatedVariable.key}\""
        }
        if ( this.type != updatedVariable.type ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"variable_type\": \"${updatedVariable.type}\""
        }
        if ( this.value != updatedVariable.value ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"value\": \"${updatedVariable.value}\""
        }
        if ( this.raw != updatedVariable.raw ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"raw\": \"${updatedVariable.raw}\""
        }

        return "{\n${json}\n}"
    }
}
