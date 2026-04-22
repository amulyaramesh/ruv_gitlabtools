package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container
import com.sf.asfcitools.Output

/**
 * The token
 */
class ApprovalRule extends Container {

    static String getCreateProjectApprovalRuleJson(Project project, String expectedApprovalRuleName, Map<String, Object> expectedApprovalRule, Map<String, BranchProtections> projectBranchProtections, List<ProjectAccessToken> projectAccessTokens) {

        String optionalSettings = ''
        if ( null != expectedApprovalRule['protectedBranches']) {
            List<Integer> ids = new ArrayList<>()
            expectedApprovalRule['protectedBranches'].each(branchName -> {
                BranchProtections branchProtections = projectBranchProtections.get(branchName)
                if ( null != branchProtections ) {
                    ids.add(Integer.parseInt(branchProtections.id))
                }
            })
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"protected_branch_ids\": [${ids.sort().join(",")}]"
        }
        if ( null != expectedApprovalRule['groups']) {
            List<Integer> ids = new ArrayList<>()
            expectedApprovalRule['groups'].each(groupName -> {
                Group existingGroup = CISetup.getGroupByName(groupName)
                if ( null != existingGroup ) {
                    ids.add(Integer.parseInt(existingGroup.id))
                }
                else {
                    Output.logWarn("Could not find group with name ${groupName}. This is required to add an approval rule for this group. Maybe the group does not exist?")
                }
            })
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"group_ids\": [${ids.sort().join(",")}]"
        }

        if ( (null != expectedApprovalRule['users']) || (null != expectedApprovalRule['projectaccesstokens']) ) {
            List<Integer> ids = new ArrayList<>()
            if (null != expectedApprovalRule['users']) {
                expectedApprovalRule['users'].each(userName -> {
                    User existingUser = CISetup.getUserByName(userName)
                    if ( null != existingUser ) {
                        ids.add(Integer.parseInt(existingUser.id))
                    }
                    else {
                        Output.logWarn("Could not find user with name ${userName}. This is required to add an approval rule for this user. Maybe the user does not exist?")
                    }
                })
            }
            if (null != expectedApprovalRule['projectaccesstokens']) {
                expectedApprovalRule['projectaccesstokens'].each(expectedTokenName -> {
                    List<ProjectAccessToken> existingTokensWithName = projectAccessTokens.findAll(token_ ->
                        (token_.name == expectedTokenName) && (true == token_.active) && (false == token_.revoked)
                    )
                    if ( 1 == existingTokensWithName.size() ) {
                        ProjectAccessToken existingTokenWithName = existingTokensWithName[0]
                        ids.add(Integer.parseInt(existingTokenWithName.userId))
                    }
                    else
                    if ( 0 == existingTokensWithName.size() ) {
                        Output.logWarn("Could not find project access token with name ${expectedTokenName}. This is required to add an approval rule for this project access token. Maybe the token does not exist?")
                    }
                    else {
                        Output.logWarn("There are multiple project access tokens with name ${expectedTokenName}. But which one should become a valid approver? This needs to be resolved manually.")
                    }
                })
            }
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"user_ids\": [${ids.sort().join(",")}]"
        }

        if ( ! optionalSettings.isEmpty() ) {
            optionalSettings = ",\n" + optionalSettings
        }

        String json = """{
  "name": "${expectedApprovalRuleName}",
  "approvals_required": ${expectedApprovalRule['approvalsRequired']}${optionalSettings}
}"""

        return json
    }

    String id
    String name
    Integer approvalsRequired
    Boolean appliesToAllProtectedBranches = false
    String rule_type = 'regular'
    List<Integer> protectedBranchIds
    List<Integer> groupIds
    List<Integer> userIds

    ApprovalRule(String id, String name, Integer approvalsRequired) {
        this.id = id
        this.name = name
        this.approvalsRequired = approvalsRequired
        this.protectedBranchIds = protectedBranchIds = new ArrayList<>()
        this.groupIds = groupIds = new ArrayList<>()
        this.userIds = userIds = new ArrayList<>()
    }

    ApprovalRule(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['name'], responseJson['approvals_required'])
        if ( null != responseJson['protected_branches'] ) {
            this.protectedBranchIds.addAll(responseJson['protected_branches'].collect {it['id']})
        }
        if ( null != responseJson['group_ids'] ) {
            this.groupIds.addAll(responseJson['groups'].collect {it['id']})
        }
        if ( null != responseJson['users'] ) {
            this.userIds.addAll(responseJson['users'].collect {it['id']})
        }
    }

    ApprovalRule(ApprovalRule toClone) {
        this(toClone.id, toClone.name, toClone.approvalsRequired)
        this.protectedBranchIds.addAll(toClone.protectedBranchIds)
        this.groupIds.addAll(toClone.groupIds)
        this.userIds.addAll(toClone.userIds)
    }

    ApprovalRule getUpdatedApprovalRule(String expectedApprovalRuleName, Map<String, Object> expectedApprovalRule, Map<String, BranchProtections> projectBranchProtections, List<ProjectAccessToken> projectAccessTokens) {
        ApprovalRule updatedApprovalRule = new ApprovalRule(this)
        boolean different = false
        if ( this.name != expectedApprovalRuleName ) {
            updatedApprovalRule.name = expectedApprovalRuleName
            different = true
        }
        if ( this.approvalsRequired != expectedApprovalRule['approvalsRequired'] ) {
            updatedApprovalRule.approvalsRequired = expectedApprovalRule['approvalsRequired']
            different = true
        }

        if ( null != expectedApprovalRule['protectedBranches'] ) {
            expectedApprovalRule['protectedBranches'].each( protectedBranchName -> {
                BranchProtections branchProtections = projectBranchProtections.get(protectedBranchName)
                if (null != branchProtections) {
                    Integer id = Integer.parseInt(branchProtections.id)
                    if (!this.protectedBranchIds.contains(id)) {
                        updatedApprovalRule.protectedBranchIds.add(id)
                        different = true
                    }
                }
                else {
                    Output.logWarn("Could not find branch protection for branch with name ${protectedBranchName}. This is required to update an approval rule for this branch. Maybe the branch does not exist?")
                }
            })
        }

        if ( null != expectedApprovalRule['groups'] ) {
            expectedApprovalRule['groups'].each( groupName -> {
                Group existingGroup = CISetup.getGroupByName(groupName)
                if ( null != existingGroup ) {
                    Integer id = Integer.parseInt(existingGroup.id)
                    if ( !this.groupIds.contains(id)) {
                        updatedApprovalRule.groupIds.add(id)
                        different = true
                    }
                }
                else {
                    Output.logWarn("Could not find group with name ${groupName}. This is required to update an approval rule for this group. Maybe the group does not exist?")
                }
            })
        }

        if ( (null != expectedApprovalRule['users']) || (null != expectedApprovalRule['projectaccesstokens']) ) {
            if (null != expectedApprovalRule['users']) {
                expectedApprovalRule['users'].each( userName -> {
                    User existingUser = CISetup.getUserByName(userName)
                    if ( null != existingUser ) {
                        Integer id = Integer.parseInt(existingUser.id)
                        if ( !this.userIds.contains(id)) {
                            updatedApprovalRule.userIds.add(id)
                            different = true
                        }
                    }
                    else {
                        Output.logWarn("Could not find user with name ${userName}. This is required to add an approval rule for this user. Maybe the group does not exist?")
                    }
                })
            }
            if (null != expectedApprovalRule['projectaccesstokens']) {
                expectedApprovalRule['projectaccesstokens'].each(expectedTokenName -> {
                    List<ProjectAccessToken> existingTokensWithName = projectAccessTokens.findAll(token_ ->
                        (token_.name == expectedTokenName) && (true == token_.active) && (false == token_.revoked)
                    )
                    if ( 1 == existingTokensWithName.size() ) {
                        ProjectAccessToken existingTokenWithName = existingTokensWithName[0]
                        Integer id = Integer.parseInt(existingTokenWithName.userId)
                        if ( !this.userIds.contains(id)) {
                            updatedApprovalRule.userIds.add(id)
                            different = true
                        }
                    }
                    else
                    if ( 0 == existingTokensWithName.size() ) {
                        Output.logWarn("Could not find project access token with name ${expectedTokenName}. This is required to add an approval rule for this project access token. Maybe the token does not exist?")
                    }
                    else {
                        Output.logWarn("There are multiple project access tokens with name ${expectedTokenName}. But which one should become a valid approver? This must to be resolved manually.")
                    }
                })
            }
        }

        return (different) ? updatedApprovalRule : null
    }

    String getUpdateApprovalRuleJson(ApprovalRule updatedApprovalRule) {
        String json = ''
        if ( this.name != updatedApprovalRule.name ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"name\": \"${updatedApprovalRule.name}\""
        }

        if ( this.approvalsRequired != updatedApprovalRule.approvalsRequired ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"approvals_required\": ${updatedApprovalRule.approvalsRequired}"
        }

        if ( this.protectedBranchIds.sort() != updatedApprovalRule.protectedBranchIds.sort() ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"protected_branch_ids\": [${updatedApprovalRule.protectedBranchIds.sort().join(",")}]"
        }
        if ( this.groupIds.sort() != updatedApprovalRule.groupIds.sort() ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"group_ids\": [${updatedApprovalRule.groupIds.sort().join(",")}]"
        }
        if ( this.userIds.sort() != updatedApprovalRule.userIds.sort() ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"user_ids\": [${updatedApprovalRule.userIds.sort().join(",")}]"
        }

        return "{\n${json}\n}"
    }
}