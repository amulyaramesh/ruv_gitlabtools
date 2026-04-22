package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container
import com.sf.asfcisetup.general.Context

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * A pipeline schedule
 */
class PipelineSchedule extends Container {

    static String getCreatePipelineScheduleJson(String expectedPipelineScheduleDescription, Map<String, Object> expectedPipelineSchedule) {
        String json = """{
  "description": "${expectedPipelineScheduleDescription}",
  "ref": "${expectedPipelineSchedule['ref']}",
  "cron": "${expectedPipelineSchedule['cron']}",
  "cron_timezone": "${expectedPipelineSchedule['timezone']}",
  "active": ${expectedPipelineSchedule['active']}
}"""

        return json
    }

    String id
    String description
    String ref
    String cron
    String timezone
    Boolean active
    List<PipelineScheduleVariable> variables

    PipelineSchedule(String id, String description, String ref, String cron, String timezone, Boolean active) {
        this.id = id
        this.description = description
        this.ref = ref
        this.cron = cron
        this.timezone = timezone
        this.active = active
    }

    PipelineSchedule(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['description'], responseJson['ref'], responseJson['cron'], responseJson['cron_timezone'], responseJson['active'])
        if ( null != responseJson['variables'] ) {
            this.variables = new ArrayList<>()
            responseJson['variables'].each {variableJson -> {
                PipelineScheduleVariable variable = new PipelineScheduleVariable(variableJson)
                this.variables.add(variable)
            }}
        }
    }

    PipelineSchedule(PipelineSchedule toClone) {
        this(toClone.id, toClone.description, toClone.ref, toClone.cron, toClone.timezone, toClone.active)
        this.variables = new ArrayList<>()
        toClone.variables.forEach(toCloneVariable -> {
            PipelineScheduleVariable variable = new PipelineScheduleVariable(toCloneVariable)
            this.variables.add(variable)
        })
    }

    PipelineSchedule getUpdatedPipelineSchedule(String expectedPipelineScheduleDescription, Map<String, Object> expectedPipelineSchedule) {
        PipelineSchedule updatedPipelineSchedule = new PipelineSchedule(this)
        boolean different = false

        if ( this.description != expectedPipelineScheduleDescription ) {
            updatedPipelineSchedule.description = expectedPipelineScheduleDescription
            different = true
        }
        if ( this.ref != expectedPipelineSchedule['ref'] ) {
            updatedPipelineSchedule.ref = expectedPipelineSchedule['ref']
            different = true
        }
        if ( this.cron != expectedPipelineSchedule['cron'] ) {
            updatedPipelineSchedule.cron = expectedPipelineSchedule['cron']
            different = true
        }
        if ( this.timezone != expectedPipelineSchedule['timezone'] ) {
            updatedPipelineSchedule.timezone = expectedPipelineSchedule['timezone']
            different = true
        }
        if ( this.active != expectedPipelineSchedule['active'] ) {
            updatedPipelineSchedule.active = expectedPipelineSchedule['active']
            different = true
        }

        return (different) ? updatedPipelineSchedule : null
    }

    String getUpdatePipelineScheduleJson(PipelineSchedule updatedPipelineSchedule) {
        String json = ''
        if ( this.description != updatedPipelineSchedule.description ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"description\": \"${updatedPipelineSchedule.description}\""
        }
        if ( this.ref != updatedPipelineSchedule.ref ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"ref\": \"${updatedPipelineSchedule.ref}\""
        }
        if ( this.cron != updatedPipelineSchedule.cron ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"cron\": \"${updatedPipelineSchedule.cron}\""
        }
        if ( this.timezone != updatedPipelineSchedule.timezone ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"cron_timezone\": \"${updatedPipelineSchedule.timezone}\""
        }
        if ( this.active != updatedPipelineSchedule.active ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"active\": \"${updatedPipelineSchedule.active}\""
        }

        return "{\n${json}\n}"
    }
}