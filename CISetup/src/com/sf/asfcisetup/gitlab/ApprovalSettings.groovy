package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container
import com.sf.asfcitools.Output

/**
 * The approval settings
 */
class ApprovalSettings extends Container {
    Map<String, Map<String, Object>> settings

    ApprovalSettings() {
        this.settings = new HashMap<>()
    }

    ApprovalSettings(ApprovalSettings toClone) {
        this.settings = new HashMap<>()
        toClone.settings.each {toCloneGroupKey, toCloneGroup -> {
            Map<String, Object> clonedGroup = new HashMap<>()
            toCloneGroup.each {toCloneSubKey, toCloneSub -> {
                clonedGroup.put(toCloneSubKey, toCloneSub)
            }}
            this.settings.put(toCloneGroupKey, clonedGroup)
        }}
    }

    ApprovalSettings(Object responseJson) {
        this()
        responseJson.each { key, value -> {
            this.settings.put(key, value)
        }}
    }

    ApprovalSettings getUpdatedApprovalSettings(Map<String, Object> expectedApprovalSettings) {
        ApprovalSettings updatedApprovalSettings = new ApprovalSettings(this)
        boolean different = false
        if (this.settings.get('allow_author_approval')['value'] != expectedApprovalSettings['allowAuthorApproval']) {
            updatedApprovalSettings.settings.get('allow_author_approval').put('value', expectedApprovalSettings['allowAuthorApproval'])
            different = true
        }
        if (this.settings.get('allow_committer_approval')['value'] != expectedApprovalSettings['allowCommitterApproval']) {
            updatedApprovalSettings.settings.get('allow_committer_approval').put('value', expectedApprovalSettings['allowCommitterApproval'])
            different = true
        }
        if (this.settings.get('allow_overrides_to_approver_list_per_merge_request')['value'] != expectedApprovalSettings['allowOverridesToApproverListPerMergeRequest']) {
            updatedApprovalSettings.settings.get('allow_overrides_to_approver_list_per_merge_request').put('value', expectedApprovalSettings['allowOverridesToApproverListPerMergeRequest'])
            different = true
        }
        if (this.settings.get('require_reauthentication_to_approve')['value'] != expectedApprovalSettings['requireReauthenticationToApprove']) {
            updatedApprovalSettings.settings.get('require_reauthentication_to_approve').put('value', expectedApprovalSettings['requireReauthenticationToApprove'])
            different = true
        }
        if (this.settings.get('retain_approvals_on_push')['value'] != expectedApprovalSettings['retainApprovalsOnPush']) {
            updatedApprovalSettings.settings.get('retain_approvals_on_push').put('value', expectedApprovalSettings['retainApprovalsOnPush'])
            different = true
        }

        return (different) ? updatedApprovalSettings : null
    }

    String getUpdateApprovalSettingsJson(ApprovalSettings updatedApprovalSettings) {
        String json = ''

        updatedApprovalSettings.settings.each {updatedGroupKey, updatedGroup -> {
            if ( this.settings.get(updatedGroupKey).get('value') != updatedGroup.get('value') ) {
                if ( updatedGroup.get('locked') ) {
                    Output.logWarn("The author approval setting in project ${expectedProjectName} is different, but locked, so this difference cannot be resolved.")
                }
                else {
                    if (!json.isEmpty()) {
                        json += ",\n"
                    }
                    json += "  \"${updatedGroupKey}\": \"${updatedGroup.get('value')}\""
                }
            }
        }}

        return "{\n${json}\n}"
    }
}