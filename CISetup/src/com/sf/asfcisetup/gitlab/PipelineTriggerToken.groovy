package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container

/**
 * The token
 */
class PipelineTriggerToken extends Token {

    static String getCreatePipelineTriggerTokenJson(Project project, String expectedTokenDescription, Map<String, Object> expectedToken) {
        String json = """{
  "description": "${expectedTokenDescription}"
}"""

        return json
    }

    PipelineTriggerToken(String id, String description, String token) {
        super(id, description, token)
    }

    PipelineTriggerToken(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['description'], responseJson['token'])
        this.setAttribute('owner', responseJson['owner'])
    }
}