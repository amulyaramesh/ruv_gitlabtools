package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container
import com.sf.asfcisetup.general.Context

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * A webhook
 */
class Webhook extends Container {

    static String getCreateWebhookJson(Project ciToolsProject, PipelineTriggerToken pipelineTriggerToken, String expectedWebhookName, Map<String, Object> expectedWebhook) {
        String url = Webhook.resolveUrlVariables(expectedWebhook['url'], ciToolsProject, pipelineTriggerToken)

        String json = """{
  "name": "${expectedWebhookName}",
  "description": "${expectedWebhook['description']}",
  "url": "${url}",
  "merge_requests_events": true,
  "push_events": false
}"""

        return json
    }

    static List<String> getUrlVariableNames(String url) {
        Pattern pattern = Pattern.compile(/\{([a-zA-Z0-9-_]+)}/)
        Matcher matcher = url =~ pattern
        List<String> variableNames = new ArrayList<>()
        while (matcher.find()) {
            String name = matcher.group(1)
            variableNames.add(name)
        }
        return variableNames
    }

    static String getUrlVariableValue(String variableName, Project ciToolsProject, PipelineTriggerToken pipelineTriggerToken) {
        String value = null
        if ( 'CITOOLS_PROJECT_ID' == variableName ) {
            value = ciToolsProject.id
        }
        else
        if ( 'PIPELINE_TRIGGER_TOKEN' == variableName ) {
            value = pipelineTriggerToken.token
        }
        return value
    }

    static String resolveUrlVariables(String url, Project ciToolsProject, PipelineTriggerToken pipelineTriggerToken) {
        List<String> variableNames = Webhook.getUrlVariableNames(url)
        variableNames.forEach(name -> {
            String value = Webhook.getUrlVariableValue(name, ciToolsProject, pipelineTriggerToken)
            url = url.replace("{${name}}", value)
        })
        return url
    }

    String id
    String name
    String description
    String url

    Webhook(String id, String name, String description, String url) {
        this.id = id
        this.name = name
        this.description = description
        this.url = url
    }

    Webhook(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['name'], responseJson['description'], responseJson['url'])
    }

    Webhook(Webhook toClone) {
        this(toClone.id, toClone.name, toClone.description, toClone.url)
    }

    Webhook getUpdatedWebhook(String expectedWebhookName, Map<String, Object> expectedWebhook) {
        Webhook updatedWebhook = new Webhook(this)
        boolean different = false

        //if ( this.name != expectedWebhookName ) {
        //    updatedWebhook.name = expectedWebhookName
        //    different = true
        //}
        if ( this.description != expectedWebhook['description'] ) {
            updatedWebhook.description = expectedWebhook['description']
            different = true
        }
        if ( this.url != expectedWebhook['url'] ) {
            updatedWebhook.url = expectedWebhook['url']
            different = true
        }

        return (different) ? updatedWebhook : null
    }

    String getUpdateWebhookJson(Project ciToolsProject, PipelineTriggerToken pipelineTriggerToken, Webhook updatedWebhook) {
        String json = ''
        if ( this.name != updatedWebhook.name ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"name\": \"${updatedWebhook.name}\""
        }
        if ( this.description != updatedWebhook.description ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"description\": \"${updatedWebhook.description}\""
        }
        if ( this.url != updatedWebhook.url ) {
            String url = Webhook.resolveUrlVariables(updatedWebhook.url, ciToolsProject, pipelineTriggerToken)

            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"url\": \"${url}\""
        }

        return "{\n${json}\n}"
    }
}