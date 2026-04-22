package com.sf.asfcisetup.gitlab
/**
 * The project access token
 */
class ProjectAccessToken extends Token {

    static Map<String, Integer> accessLevels = new HashMap<>()
    static List<String> scopeValues = new ArrayList<>()
    static {
        accessLevels.put('Guest', 10)
        accessLevels.put('Planner', 15)
        accessLevels.put("Reporter", 20)
        accessLevels.put("Developer", 30)
        accessLevels.put('Maintainer', 40)
        accessLevels.put("Owner", 50)
        accessLevels.put('Administrator', 60)

        //https://docs.gitlab.com/user/project/settings/project_access_tokens/#scopes-for-a-project-access-token
        scopeValues.add('api')
        scopeValues.add('read_api')
        scopeValues.add('read_registry')
        scopeValues.add('write_registry')
        scopeValues.add('read_repository')
        scopeValues.add('write_repository')
        scopeValues.add('create_runner')
        scopeValues.add('manage_runner')
        scopeValues.add('ai_features')
        scopeValues.add('k8s_proxy')
        scopeValues.add('self_rotate')
    }

    static String getCreateProjectAccessTokenJson(String expectedTokenName, Map<String, Object> expectedToken) {
        String json = """{
  "name": "${expectedTokenName}",
  "description": "${expectedToken['description']}\""""
        if ( null != expectedToken['role'] ) {
            Integer accessLevel = ProjectAccessToken.accessLevels.get(expectedToken['role'])
            if ( null == accessLevel ) {
                throw new RuntimeException("Cannot handle access level ${expectedToken['role']} of project access token ${expectedTokenName}. Allowed is 'Guest', 'Planner', 'Reporter', 'Developer', 'Maintainer' and 'Owner'.")
            }
            json = """${json},
"access_level": ${accessLevel}"""
        }

        if ( (null != expectedToken['expiresAt']) && (!((String)expectedToken['expiresAt']).isBlank()) ) {
            if ( ! (expectedToken['expiresAt'] =~ /\d\d\d\d-\d\d-\d\d/) ) {
                throw new RuntimeException("Cannot handle expiration date ${expectedToken['expiresAt']} of project access token ${expectedTokenName}. Format is 'YYYY-MM-DD'.")
            }
            json = """${json},
"expires_at": "${expectedToken['expiresAt']}\""""
        }
        else {
            json = """${json},
"expires_at": null"""
        }

        verifyScopes(expectedTokenName, (List<String>)expectedToken['scopes'])
        json = """${json},
  "scopes": ${getScopeString(expectedToken['scopes'])}"""
        json = """${json}
}"""

        return json
    }

    /**
     * Verifies that scopes are valid
     * @param expectedTokenName
     * @param scopes
     * @return
     */
    static verifyScopes(String expectedTokenName, List<String> scopes) {
        scopes.forEach(scope -> {
            if ( ! scopeValues.contains(scope)) {
                throw new RuntimeException("Cannot handle scope ${scope} of project access token ${expectedTokenName}. See https://docs.gitlab.com/api/project_access_tokens/#create-a-project-access-token vor valid values.")
            }
        })
    }

    static String getScopeString(List<String> scopes) {
        String scopeString = '';
        scopes.forEach(scope -> {
            if ( ! scopeString.isBlank() ) {
                scopeString += ',';
            }
            scopeString += '"' + scope + '"'
        })
        return '[' + scopeString + ']';
    }

    String name
    String userId
    String expiresAt
    boolean active
    boolean revoked
    int accessLevel
    List<String> scopes

    ProjectAccessToken(ProjectAccessToken toClone) {
        super(toClone.id, toClone.description, toClone.token)
        this.name = toClone.name
        this.userId = toClone.userId
        this.expiresAt = toClone.expiresAt
        this.active = toClone.active
        this.revoked = toClone.revoked
        this.accessLevel = toClone.accessLevel
        this.scopes = toClone.scopes
    }

    ProjectAccessToken(String id, String name, String userId, String description, String expiresAt, boolean active, boolean revoked, int accessLevel, List<String> scopes, String token) {
        super(id, description, token)
        this.name = name
        this.userId = userId
        this.expiresAt = expiresAt
        this.active = active
        this.revoked = revoked
        this.accessLevel = accessLevel
        this.scopes = scopes
    }

    ProjectAccessToken(Object responseJson) {
        this(responseJson['id'].toString(), (String)responseJson['name'],  (String)responseJson['user_id'].toString(), (String)responseJson['description'], (String)responseJson['expires_at'], (boolean)responseJson['active'], (boolean)responseJson['revoked'], (int)responseJson['access_level'], (List<String>)responseJson['scopes'], (String)responseJson['token'])
    }

    ProjectAccessToken getUpdatedProjectAccessToken(String expectedTokenName, Map<String, Object> expectedToken) {
        ProjectAccessToken updatedToken = new ProjectAccessToken(this)
        boolean different = false
        if ( this.name != expectedTokenName ) {
            updatedToken.name = expectedTokenName
            different = true
        }
        //if ( this.userId != expectedToken['userId'] ) {
        //    updatedToken.userId = expectedToken['userId']
        //    different = true
        //}
        if ( this.description != expectedToken['description'] ) {
            updatedToken.description = expectedToken['description']
            different = true
        }
        if ( (null != expectedToken['expiresAt']) && ( !((String)expectedToken['expiresAt']).isBlank()) ) {
            if ( ! (expectedToken['expiresAt'] =~ /\d\d\d\d-\d\d-\d\d/) ) {
                throw new RuntimeException("Cannot handle expiration date ${expectedToken['expiresAt']} of project access token ${expectedTokenName}. Format is 'YYYY-MM-DD'.")
            }
            if ( this.expiresAt != expectedToken['expiresAt'] ) {
                updatedToken.expiresAt = expectedToken['expiresAt']
                different = true
            }
        }
        //if ( this.active != expectedToken['active'] ) {
        //    updatedToken.active = expectedToken['active']
        //    different = true
        //}
        //if ( this.revoked != expectedToken['revoked'] ) {
        //    updatedToken.revoked = expectedToken['revoked']
        //    different = true
        //}
        Integer accessLevel = ProjectAccessToken.accessLevels.get(expectedToken['role'])
        if ( null == accessLevel ) {
            throw new RuntimeException("Cannot handle access level ${expectedToken['role']} of project access token ${expectedTokenName}. Allowed is 'Guest', 'Planner', 'Reporter', 'Developer', 'Maintainer' and 'Owner'.")
        }
        if ( this.accessLevel != accessLevel ) {
            updatedToken.accessLevel = accessLevel
            different = true
        }
        verifyScopes(expectedTokenName, (List<String>)expectedToken['scopes'])
        if ( !this.scopes.sort().equals(((List<String>)expectedToken['scopes']).sort()) ) {
            updatedToken.scopes = (List<String>)expectedToken['scopes']
            different = true
        }

        return (different) ? updatedToken : null
    }
}