package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container

/**
 * A branch
 */
class Branch extends Container {
    static String getCreateBranchJson(Project project, String expectedBranchName, Map<String, Object> expectedBranch) {
        String json = """{
  "branch": "${expectedBranchName}",
  "ref": "${expectedBranch['baseBranch']}"
}"""

        return json
    }

    String name
    String web_url
    boolean default_
    boolean protected_

    Branch(String name, String web_url, boolean default_, boolean protected_) {
        this.name = name
        this.web_url = web_url
        this.default_ = default_
        this.protected_ = protected_
    }

    Branch(Branch toClone) {
        this(toClone.name, toClone.web_url, toClone.default_, toClone.protected_)
    }

    Branch(Object responseJson) {
        this(responseJson['name'], responseJson['web_url'], responseJson['default'], responseJson['protected'])
    }

    Branch getUpdatedBranch(String expectedBranchName, Map<String, Object> expectedBranch) {
        Branch updatedBranch = new Branch(this)
        boolean different = false
        if ( this.name != expectedBranchName ) {
            updatedBranch.name = expectedBranchName
            different = true
        }
        //if ( this.web_url != expectedBranch['web_url'] ) {
        //    updatedBranch.web_url = expectedVariable['web_url']
        //    different = true
        //}
        //if ( this.default_ != expectedBranch['default'] ) {
        //    updatedBranch.default_ = expectedVariable['default']
        //    different = true
        //}
        //if ( this.protected_ != expectedBranch['protected'] ) {
        //    updatedBranch.protected_ = expectedVariable['protected']
        //    different = true
        //}

        return (different) ? updatedBranch : null
    }

    String getUpdateBranchJson(Branch updatedBranch) {
        String json = ''
        if ( this.name != updatedBranch.name ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"branch\": \"${updatedBranch.branch}\""
        }
        //if ( this.web_url != updatedBranch.web_url ) {
        //    if ( ! json.isEmpty() ) {
        //        json += ",\n"
        //    }
        //    json += "  \"web_url\": \"${updatedBranch.web_url}\""
        //}
        //if ( this.default_ != updatedBranch.default_ ) {
        //    if ( ! json.isEmpty() ) {
        //        json += ",\n"
        //    }
        //    json += "  \"default\": \"${updatedBranch.default_}\""
        //}
        //if ( this.protected_ != updatedBranch.protected_ ) {
        //    if ( ! json.isEmpty() ) {
        //        json += ",\n"
        //    }
        //    json += "  \"protected\": \"${updatedBranch.protected_}\""
        //}

        return "{\n${json}\n}"
    }
}