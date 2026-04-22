package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container
import com.sf.asfcitools.Output

/**
 * A branch protection
 */
class BranchProtections extends Container {
    static Map<String, Integer> accessLevels = new HashMap<>()
    static Map<String, String> protectionTypesGet = new HashMap<>()
    static Map<String, String> protectionTypesSet = new HashMap<>()
    static {
        accessLevels.put('NoAccess', 0)
        accessLevels.put('Developer', 30)
        accessLevels.put('Maintainer', 40)
        accessLevels.put('Administrator', 60)

        protectionTypesGet.put('mergeAccessLevels', 'merge_access_levels')
        protectionTypesGet.put('pushAccessLevels', 'push_access_levels')
        protectionTypesGet.put('unprotectAccessLevels', 'unprotect_access_levels')

        protectionTypesSet.put('mergeAccessLevels', 'allowed_to_merge')
        protectionTypesSet.put('pushAccessLevels', 'allowed_to_push')
        protectionTypesSet.put('unprotectAccessLevels', 'allowed_to_unprotect')
    }

    class Protection {
        String id
        Integer accessLevel
        Integer userId
        Integer groupId
        Integer deployKey
        //String accessLevelDescription

        Protection(String id, Integer accessLevel, Integer userId, Integer groupId, Integer deployKey) {
            this.id = id
            this.accessLevel = accessLevel
            this.userId = userId
            this.groupId = groupId
            this.deployKey = deployKey
        }

        Protection(Protection protection) {
            this(protection.id, protection.accessLevel, protection.userId, protection.groupId, protection.deployKey)
        }

        Protection(Object responseJson) {
            this(responseJson['id'], responseJson['access_level'], responseJson['user_id'], responseJson['group_id'], responseJson['deploy_key_id'])
        }
    }

    static String getCreateBranchProtectionJson(Project project, String expectedBranchName, Map<String, Object> expectedBranchProtections) {
        String json = """{
  "name": "${expectedBranchName}",
  "allow_force_push": ${expectedBranchProtections['allowForcePush']}"""

        ["pushAccessLevels", "mergeAccessLevels", "unprotectAccessLevels"].forEach(expectedProtectionType -> {
            String protectionTypeSet = BranchProtections.protectionTypesSet.get(expectedProtectionType)
            List<Map<String, Object>> expectedProtectionsForType = expectedBranchProtections[expectedProtectionType]
            if ( null != expectedProtectionsForType ) {
                String typeJsonList = ''
                expectedProtectionsForType.each {expectedProtectionForType -> {
                    String typeJson = ''
                    if ( null != expectedProtectionForType['accessLevel'] ) {
                        Integer accessLevel = BranchProtections.accessLevels.get(expectedProtectionForType['accessLevel'])
                        if ( null == accessLevel ) {
                            throw new RuntimeException("Cannot handle branch protection access level ${expectedProtectionForType['accessLevel']}. Allowed is 'NoAccess', 'Developer', 'Maintainer' and 'Administrator'.")
                        }
                        else {
                            if (!typeJson.isEmpty()) {
                                typeJson += ",\n"
                            }
                            typeJson += "      \"access_level\": ${accessLevel}"
                        }
                    }

                    if ( null != expectedProtectionForType['user'] ) {
                        User user = CISetup.getUserByName(expectedProtectionForType['user'])
                        if ( null == user ) {
                            //throw new RuntimeException("Cannot handle branch protection user ${expectedProtectionForType['user']}. The user has not been found, or it is locked or inactive.")
                            Output.logWarn("Cannot handle branch protection user ${expectedProtectionForType['user']}. The user has not been found.")
                        }
                        else {
                            if (!typeJson.isEmpty()) {
                                typeJson += ",\n"
                            }
                            typeJson += "      \"user_id\": ${user.id}"
                        }
                    }
                    else
                    if ( null != expectedProtectionForType['group'] ) {
                        Group group = CISetup.getGroupByName(expectedProtectionForType['group'])
                        if ( null == group ) {
                            //throw new RuntimeException("Cannot handle branch protection group ${expectedProtectionForType['group']}. The group has not been found.")
                            Output.logWarn("Cannot handle branch protection group ${expectedProtectionForType['group']}. The group has not been found.")
                        }
                        else {
                            if (!typeJson.isEmpty()) {
                                typeJson += ",\n"
                            }
                            typeJson += "      \"group_id\": ${group.id}"
                        }
                    }
                    //if ( null != expectedProtectionForType['accessLevelDescription'] ) {
                    //    if (!typeJson.isEmpty()) {
                    //        typeJson += ",\n"
                    //    }
                    //    typeJson += "    \"access_level_description\": \"${expectedProtectionForType['accessLevelDescription']}\""
                    //}
                    if ( ! typeJsonList.isEmpty() ) {
                        typeJsonList += ",\n"
                    }
                    typeJsonList += "    {\n${typeJson}\n    }"
                }}
                if ( ! typeJsonList.isEmpty() ) {
                    json += ",\n  \"${protectionTypeSet}\": [\n${typeJsonList}\n  ]"
                }
            }
        })

        json += "\n}"
        return json
    }

    String id
    String name
    boolean allowForcePush
    boolean codeOwnerApprovalRequired
    boolean inherit
    Map<String, List<Protection>> protections

    BranchProtections(String id, String name, boolean allowForcePush, boolean codeOwnerApprovalRequired, boolean inherit) {
        this.id = id
        this.name = name
        this.allowForcePush = allowForcePush
        this.codeOwnerApprovalRequired = codeOwnerApprovalRequired
        this.inherit = inherit
        this.protections = new HashMap<>()
    }

    BranchProtections(BranchProtections toClone) {
        this(toClone.id, toClone.name, toClone.allowForcePush, toClone.codeOwnerApprovalRequired, toClone.inherit)

        ["push_access_levels", "merge_access_levels", "unprotect_access_levels"].forEach(protectionType -> {
            List<Protection> protectionsForType = toClone.protections[protectionType]
            if (null != protectionsForType) {
                List<Protection> protections = new ArrayList<>()
                protectionsForType.forEach(protectionForType -> {
                    Protection protection = new Protection(protectionForType)
                    protections.add(protection)
                })
                this.protections.put(protectionType, protections)
            }
        })
    }

    BranchProtections(Object responseJson) {
        this(responseJson['id'], responseJson['name'], responseJson['allow_force_push'], responseJson['code_owner_approval_required'], responseJson['inherit'])

        ["push_access_levels", "merge_access_levels", "unprotect_access_levels"].forEach(protectionType -> {
            List<Map<String, Object>> protectionsForType = responseJson[protectionType]
            if (null != protectionsForType) {
                List<Protection> protections = new ArrayList<>()
                protectionsForType.forEach(protectionForType -> {
                    Protection protection = new Protection(protectionForType)
                    protections.add(protection)
                })
                this.protections.put(protectionType, protections)
            }
        })
    }

    BranchProtections getUpdatedBranchProtection(String expectedBranchName, Map<String, Object> expectedBranchProtections) {
        BranchProtections updatedBranchProtections = new BranchProtections(this)
        boolean different = false
        if ( this.name != expectedBranchName ) {
            updatedBranchProtections.name = expectedBranchName
            different = true
        }
        if ( this.allowForcePush != expectedBranchProtections['allowForcePush'] ) {
            updatedBranchProtections.allowForcePush = expectedBranchProtections['allowForcePush']
            different = true
        }
        if ( (null != expectedBranchProtections['code_owner_approval_required']) && (this.codeOwnerApprovalRequired != expectedBranchProtections['code_owner_approval_required']) ) {
            updatedBranchProtections.codeOwnerApprovalRequired = expectedBranchProtections['code_owner_approval_required']
            different = true
        }

        ["pushAccessLevels", "mergeAccessLevels", "unprotectAccessLevels"].forEach(expectedProtectionType -> {
            String protectionTypeGet = BranchProtections.protectionTypesGet.get(expectedProtectionType)
            String protectionTypeSet = BranchProtections.protectionTypesSet.get(expectedProtectionType)
            List<Map<String, Object>> expectedProtectionsForType = expectedBranchProtections[expectedProtectionType]
            if (null != expectedProtectionsForType) {
                expectedProtectionsForType.each { expectedProtectionForType -> {
                    Integer accessLevel = BranchProtections.accessLevels[expectedProtectionForType['accessLevel']]
                    String userId = null
                    if ( null != expectedProtectionForType['user'] ) {
                        User user = CISetup.getUserByName(expectedProtectionForType['user'])
                        userId = user.id
                    }
                    String groupId = null
                    if ( null != expectedProtectionForType['group'] ) {
                        Group group = CISetup.getGroupByName(expectedProtectionForType['group'])
                        groupId = group.id
                    }
                    Protection protection = this.protections[protectionTypeGet].find(protection_ ->
                            ((protection_.accessLevel == accessLevel) &&
                             (protection_.userId == userId) &&
                             (protection_.groupId == groupId))
                    )
                    if ( null == protection ) {
                        Protection newProtection = new Protection(null, accessLevel, userId, groupId, null)
                        if ( null == updatedBranchProtections.protections[protectionTypeSet] ) {
                            updatedBranchProtections.protections[protectionTypeSet] = new ArrayList<>()
                        }
                        updatedBranchProtections.protections[protectionTypeSet].add(newProtection)
                        different = true
                    }
                }}
            }
        })

        return (different) ? updatedBranchProtections : null
    }

    String getUpdateBranchProtectionsJson(BranchProtections updatedBranchProtections) {
        String json = ''
        if ( this.name != updatedBranchProtections.name ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"name\": \"${updatedBranchProtections.name}\""
        }
        if ( this.allowForcePush != updatedBranchProtections.allowForcePush ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"allow_force_push\": \"${updatedBranchProtections.allowForcePush}\""
        }
        if ( this.codeOwnerApprovalRequired != updatedBranchProtections.codeOwnerApprovalRequired ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"code_owner_approval_required\": \"${updatedBranchProtections.codeOwnerApprovalRequired}\""
        }

        ["push_access_levels", "merge_access_levels", "unprotect_access_levels"].forEach(protectionType -> {
            List<Protection> updatedProtectionsForType = updatedBranchProtections.protections[protectionType]
            if (null != updatedProtectionsForType) {
                String typeJsonList = ''
                updatedProtectionsForType.forEach(updatedProtectionForType -> {
                    String typeJson = ''
                    if ( null != updatedProtectionForType.accessLevel ) {
                        if (!typeJson.isEmpty()) {
                            typeJson += ",\n"
                        }
                        typeJson += "    \"access_level\": ${accessLevel}"
                    }

                    if ( null != updatedProtectionForType.userId ) {
                        if (!typeJson.isEmpty()) {
                            typeJson += ",\n"
                        }
                        typeJson += "    \"user_id\": ${user.id}"
                    }
                    else
                    if ( null != updatedProtectionForType.groupId ) {
                        if (!typeJson.isEmpty()) {
                            typeJson += ",\n"
                        }
                        typeJson += "    \"groupId\": ${group.id}"
                    }
                    //if ( null != updatedProtectionForType.accessLevelDescription ) {
                    //    if (!typeJson.isEmpty()) {
                    //        typeJson += ",\n"
                    //    }
                    //    typeJson += "    \"access_level_description\": \"${updatedProtectionForType.accessLevelDescription}\""
                    //}
                    //json += ",\n  \"${protectionType}\": {\n${typeJson}\n  }"
                    if ( ! typeJsonList.isEmpty() ) {
                        typeJsonList += ",\n"
                    }
                    typeJsonList += "    {\n${typeJson}\n    }"
                })
                if ( ! typeJsonList.isEmpty() ) {
                    json += ",\n  \"${protectionType}\": [\n${typeJsonList}\n  ]"
                }
            }
        })
        return "{\n${json}\n}"
    }
}
