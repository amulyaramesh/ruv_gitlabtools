package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container

/**
 * A project read from the CI application
 */
class Variable extends Container {
    static String getCreateVariableJson(groupOrProject, String expectedVariableKey, Map<String, Object> expectedVariable) {
        String json = """{
  "key": "${expectedVariableKey}",
  "description": "${expectedVariable['description']}",
  "variable_type": "${expectedVariable['variable_type']}",
  "value": "${expectedVariable['value']}",
  "environment_scope": "${(null != expectedVariable['environment_scope']) ? expectedVariable['environment_scope'] : '*'}",
  "protected":${expectedVariable['protected']},
  "raw": ${expectedVariable['raw']},
  "masked": ${expectedVariable['masked']},
  "masked_and_hidden": ${expectedVariable['masked_and_hidden']}
}"""

        return json
    }

    String key
    Object value
    String description

    Variable(String key, Object value, String description) {
        this.key = key
        this.value = value
        this.description = description
    }

    Variable(Variable toClone) {
        this(toClone.key, toClone.value, toClone.description)
        this.setAttribute('variable_type', toClone.getAttribute('variable_type'))
        this.setAttribute('environment_scope', toClone.getAttribute('environment_scope'))
        this.setAttribute('protected', toClone.getAttribute('protected'))
        this.setAttribute('raw', toClone.getAttribute('raw'))
        this.setAttribute('masked', toClone.getAttribute('masked'))
        this.setAttribute('masked_and_hidden', toClone.getAttribute('masked_and_hidden'))
    }

    Variable(Object responseJson) {
        this(responseJson['key'], responseJson['value'], responseJson['description'])
        this.setAttribute('variable_type', responseJson['variable_type'])
        this.setAttribute('environment_scope', responseJson['environment_scope'])
        this.setAttribute('protected', responseJson['protected'])
        this.setAttribute('raw', responseJson['raw'])
        this.setAttribute('masked', responseJson['masked'])
        //this.setAttribute('masked_and_hidden', responseJson['masked_and_hidden'])
        this.setAttribute('masked_and_hidden', responseJson['hidden'])
    }

    Variable getUpdatedVariable(String expectedVariableKey, Map<String, Object> expectedVariable) {
        Variable updatedVariable = new Variable(this)
        boolean different = false
        //if ( this.key != expectedVariableKey ) {
        //    updatedVariable.key = expectedVariableKey
        //    different = true
        //}
        if ( (null != this.value) && (! ((String)this.value).isEmpty()) ) {
            //The existing value is not empty
            if ( (null != expectedVariable['value']) && (! ((String)expectedVariable['value']).isEmpty()) ) {
                //The expected value is not empty
                if ( updatedVariable.value != expectedVariable['value'] ) {
                    //The values are different.
                    //Overwrite it
                    updatedVariable.value = expectedVariable['value']
                    different = true
                }
            }
            else {
                //The expected value is empty.
                //Do not overwrite it.
            }
        }
        else {
            //The existing value is empty
            if ( (null != expectedVariable['value']) && (! ((String)expectedVariable['value']).isEmpty()) ) {
                //The expected value is not empty
                //Overwrite it
                updatedVariable.value = expectedVariable['value']
                different = true
            }
        }
        if ( this.description != expectedVariable['description'] ) {
            updatedVariable.description = expectedVariable['description']
            different = true
        }
        if ( !compareAttribute('variable_type', expectedVariable['variable_type']) ) {
            updatedVariable.setAttribute('variable_type', expectedVariable['variable_type'])
            different = true
        }
        if ( null != expectedVariable['environment_scope']) {
            if ( !compareAttribute('environment_scope', expectedVariable['environment_scope']) ) {
                updatedVariable.setAttribute('environment_scope', expectedVariable['environment_scope'])
                different = true
            }
        }
        else {
            if ( this.getAttribute('environment_scope') != '*' ) {
                updatedVariable.setAttribute('environment_scope', '*')
                different = true
            }
        }

        if ( !compareAttribute('protected', expectedVariable['protected']) ) {
            updatedVariable.setAttribute('protected', expectedVariable['protected'])
            different = true
        }
        if ( !compareAttribute('raw', expectedVariable['raw']) ) {
            updatedVariable.setAttribute('raw', expectedVariable['raw'])
            different = true
        }
        if ( !compareAttribute('masked', expectedVariable['masked']) ) {
            updatedVariable.setAttribute('masked', expectedVariable['masked'])
            different = true
        }
        if ( !compareAttribute('masked_and_hidden', expectedVariable['masked_and_hidden']) ) {
            updatedVariable.setAttribute('masked_and_hidden', expectedVariable['masked_and_hidden'])
            different = true
        }

        return (different) ? updatedVariable : null
    }

    String getUpdateVariableJson(Variable updatedVariable) {
        String json = ''
        if ( this.value != updatedVariable.value ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"value\": \"${updatedVariable.value}\""
        }
        if ( this.description != updatedVariable.description ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"description\": \"${updatedVariable.description}\""
        }
        json += this.getUpdatedAttributeJson('variable_type', updatedVariable.getAttribute('variable_type'), json)
        json += this.getUpdatedAttributeJson('environment_scope', updatedVariable.getAttribute('environment_scope'), json)
        json += this.getUpdatedAttributeJson('protected', updatedVariable.getAttribute('protected'), json)
        json += this.getUpdatedAttributeJson('raw', updatedVariable.getAttribute('raw'), json)
        json += this.getUpdatedAttributeJson('masked', updatedVariable.getAttribute('masked'), json)
        json += this.getUpdatedAttributeJson('masked_and_hidden', updatedVariable.getAttribute('masked_and_hidden'), json)

        return "{\n${json}\n}"
    }
}