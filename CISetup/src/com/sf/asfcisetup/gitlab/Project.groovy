package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container

/**
 * A project read from the CI application
 */
class Project extends Container {

    static String getCreateProjectJson(Group group, String expectedProjectName, Map<String, Object> expectedProject) {
        String optionalSettings = ''
        if ( null != expectedProject['description']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """
  "description": "${expectedProject['description']}"
"""
        }
        //if ( null != expectedProject['defaultBranch']) {
        //    if ( ! optionalSettings.isEmpty() ) {
        //        optionalSettings += ",\n"
        //    }
        //    optionalSettings += """
//  "default_branch": "${expectedProject['defaultBranch']}"
//"""
        //}
        if ( null != expectedProject['mergeCommitTemplate']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"merge_commit_template\": \"${expectedProject['mergeCommitTemplate']}\""
        }
        if ( null != expectedProject['squashCommitTemplate']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"squash_commit_template\": \"${expectedProject['squashCommitTemplate']}\""
        }
        if ( null != expectedProject['squashOption']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"squash_option\": \"${expectedProject['squashOption']}\""
        }
        if ( null != expectedProject['onlyAllowMergeIfPipelineSucceeds']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"only_allow_merge_if_pipeline_succeeds\": ${expectedProject['onlyAllowMergeIfPipelineSucceeds']}"
        }
        if ( null != expectedProject['removeSourceBranchAfterMerge']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"remove_source_branch_after_merge\": ${expectedProject['removeSourceBranchAfterMerge']}"
        }
        if ( null != expectedProject['pipelineVariablesMinimumOverrideRole']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"ci_pipeline_variables_minimum_override_role\": \"${expectedProject['pipelineVariablesMinimumOverrideRole']}\""
        }
        if ( null != expectedProject['gitStrategy']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += "  \"build_git_strategy\": \"${expectedProject['gitStrategy']}\""
        }

        if ( ! optionalSettings.isEmpty() ) {
            optionalSettings = ",\n" + optionalSettings
        }

        String json = """{
  "name": "${expectedProjectName}",
  "path": "${expectedProjectName}",
  "namespace_id": "${group.id}",
  "visibility": "internal"${optionalSettings}
}"""

        return json
    }

    static String getForkProjectJson(Group group, String expectedProjectName, Map<String, Object> expectedProject, String forkFromBranch) {
        String optionalSettings = ''
        if ( null != expectedProject['description']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """,
  "description": "${expectedProject['description']}"
"""
        }
        //if ( null != expectedProject['defaultBranch']) {
        //    if ( ! optionalSettings.isEmpty() ) {
        //        optionalSettings += ",\n"
        //    }
        //    optionalSettings += """,
//  "default_branch": "${expectedProject['defaultBranch']}"
//"""
        //}
        if ( null != expectedProject['mergeCommitTemplate']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """,
  "merge_commit_template": "${expectedProject['mergeCommitTemplate']}"
"""
        }
        if ( null != expectedProject['squashCommitTemplate']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """,
  "squash_commit_template": "${expectedProject['squashCommitTemplate']}"
"""
        }
        if ( null != expectedProject['squashOption']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """,
  "squash_option": "${expectedProject['squashOption']}"
"""
        }
        if ( null != expectedProject['onlyAllowMergeIfPipelineSucceeds']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """,
  "only_allow_merge_if_pipeline_succeeds": "${expectedProject['onlyAllowMergeIfPipelineSucceeds']}"
"""
        }
        if ( null != expectedProject['removeSourceBranchAfterMerge']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """,
  "remove_source_branch_after_merge": "${expectedProject['removeSourceBranchAfterMerge']}"
"""
        }
        if ( null != expectedProject['pipelineVariablesMinimumOverrideRole']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """,
  "ci_pipeline_variables_minimum_override_role": "${expectedProject['pipelineVariablesMinimumOverrideRole']}"
"""
        }
        if ( null != expectedProject['gitStrategy']) {
            if ( ! optionalSettings.isEmpty() ) {
                optionalSettings += ",\n"
            }
            optionalSettings += """,
  "build_git_strategy": "${expectedProject['gitStrategy']}"
"""
        }

        String json = """{
  "name": "${expectedProjectName}",
  "path": "${expectedProjectName}",
  "namespace_id": ${group.id},
  "branches": "${forkFromBranch}",
  "squash_option":"default_on",
  "visibility": "internal"${optionalSettings}
}"""

        return json
    }

    String id
    String name
    String description
    String url
    String defaultBranch

    Project(String id, String name, String description, String url, String defaultBranch) {
        this.id = id
        this.name = name
        this.description = description
        this.url = url
        this.defaultBranch = defaultBranch
    }

    Project(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['name'], responseJson['description'], responseJson['web_url'], responseJson['default_branch'])
        this.setAttribute('path', responseJson['path'])
        this.setAttribute('namespace_id', responseJson['namespace']['id'])
        this.setAttribute('namespace_name', responseJson['namespace']['name'])
        this.setAttribute('namespace_path', responseJson['namespace']['path'])
        this.setAttribute('import_status', responseJson['import_status'])
        this.setAttribute('merge_commit_template', responseJson['merge_commit_template'])
        this.setAttribute('squash_commit_template', responseJson['squash_commit_template'])
        this.setAttribute('squash_option', responseJson['squash_option'])
        this.setAttribute('only_allow_merge_if_pipeline_succeeds', responseJson['only_allow_merge_if_pipeline_succeeds'])
        this.setAttribute('remove_source_branch_after_merge', responseJson['remove_source_branch_after_merge'])
        this.setAttribute('remove_source_branch_after_merge', responseJson['remove_source_branch_after_merge'])
        this.setAttribute('ci_pipeline_variables_minimum_override_role', responseJson['ci_pipeline_variables_minimum_override_role'])
        this.setAttribute('build_git_strategy', responseJson['build_git_strategy'])
    }

    Project(Project toClone) {
        this(toClone.id, toClone.name, toClone.description, toClone.url, toClone.defaultBranch)
        this.setAttribute('path', toClone.getAttribute('path'))
        this.setAttribute('namespace_id', toClone.getAttribute('namespace_id'))
        this.setAttribute('namespace_name', toClone.getAttribute('namespace_name'))
        this.setAttribute('namespace_path', toClone.getAttribute('namespace_path'))
        this.setAttribute('import_status', toClone.getAttribute('import_status'))
        this.setAttribute('merge_commit_template', toClone.getAttribute('merge_commit_template'))
        this.setAttribute('squash_commit_template', toClone.getAttribute('squash_commit_template'))
        this.setAttribute('squash_option', toClone.getAttribute('squash_option'))
        this.setAttribute('only_allow_merge_if_pipeline_succeeds', toClone.getAttribute('only_allow_merge_if_pipeline_succeeds'))
        this.setAttribute('remove_source_branch_after_merge', toClone.getAttribute('remove_source_branch_after_merge'))
        this.setAttribute('ci_pipeline_variables_minimum_override_role', toClone.getAttribute('ci_pipeline_variables_minimum_override_role'))
        this.setAttribute('build_git_strategy', toClone.getAttribute('build_git_strategy'))
    }

    Project getUpdatedProject(String expectedProjectName, Map<String, Object> expectedProject) {
        Project updatedProject = new Project(this)
        boolean different = false
        //if ( this.name != expectedProjectName ) {
        //    updatedProject.name = expectedProjectName
        //    different = true
        //}
        if ( null != expectedProject['description'] ) {
            if ( this.description != expectedProject['description'] ) {
                updatedProject.description = expectedProject['description']
                different = true
            }
        }
        //if ( this.url != expectedProject['url'] ) {
        //    updatedProject.url = expectedProject['url']
        //    different = true
        //}
        //if ( this.url != expectedProject['defaultBranch'] ) {
        //    updatedProject.defaultBranch = expectedProject['defaultBranch']
        //    different = true
        //}
        //if ( !compareAttribute('path', expectedProject['path']) ) {
        //    updatedProject.setAttribute('path', expectedProject['path'])
        //    different = true
        //}
        //if ( !compareAttribute('namespace_id', expectedProject['namespace_id']) ) {
        //    updatedProject.setAttribute('namespace_id', expectedProject['namespace_id'])
        //    different = true
        //}
        //if ( !compareAttribute('namespace_name', expectedProject['namespace_name']) ) {
        //    updatedProject.setAttribute('namespace_name', expectedProject['namespace_name'])
        //    different = true
        //}
        //if ( !compareAttribute('namespace_path', expectedProject['namespace_path']) ) {
        //    updatedProject.setAttribute('namespace_path', expectedProject['namespace_path'])
        //    different = true
        //}
        //if ( !compareAttribute('import_status', expectedProject['import_status']) ) {
        //    updatedProject.setAttribute('import_status', expectedProject['import_status'])
        //    different = true
        //}
        if ( null != expectedProject['squashOption'] ) {
            if ( !compareAttribute('squash_option', expectedProject['squashOption']) ) {
                updatedProject.setAttribute('squash_option', expectedProject['squashOption'])
                different = true
            }
        }
        if ( null != expectedProject['mergeCommitTemplate'] ) {
            String patched = ((String)expectedProject['mergeCommitTemplate']).replaceAll(/\\n/, "\n")
            if ( !compareAttribute('merge_commit_template', patched) ) {
                updatedProject.setAttribute('merge_commit_template', expectedProject['mergeCommitTemplate'])
                different = true
            }
        }
        if ( null != expectedProject['squashCommitTemplate'] ) {
            String patched = ((String)expectedProject['squashCommitTemplate']).replaceAll(/\\n/, "\n")
            if ( !compareAttribute('squash_commit_template', patched) ) {
                updatedProject.setAttribute('squash_commit_template', expectedProject['squashCommitTemplate'])
                different = true
            }
        }
        if ( null != expectedProject['onlyAllowMergeIfPipelineSucceeds'] ) {
            if ( !compareAttribute('only_allow_merge_if_pipeline_succeeds', expectedProject['onlyAllowMergeIfPipelineSucceeds']) ) {
                updatedProject.setAttribute('only_allow_merge_if_pipeline_succeeds', expectedProject['onlyAllowMergeIfPipelineSucceeds'])
                different = true
            }
        }
        if ( null != expectedProject['removeSourceBranchAfterMerge'] ) {
            if ( !compareAttribute('remove_source_branch_after_merge', expectedProject['removeSourceBranchAfterMerge']) ) {
                updatedProject.setAttribute('remove_source_branch_after_merge', expectedProject['removeSourceBranchAfterMerge'])
                different = true
            }
        }
        if ( null != expectedProject['pipelineVariablesMinimumOverrideRole'] ) {
            if ( !compareAttribute('ci_pipeline_variables_minimum_override_role', expectedProject['pipelineVariablesMinimumOverrideRole']) ) {
                updatedProject.setAttribute('ci_pipeline_variables_minimum_override_role', expectedProject['pipelineVariablesMinimumOverrideRole'])
                different = true
            }
        }
        if ( null != expectedProject['gitStrategy'] ) {
            if ( !compareAttribute('build_git_strategy', expectedProject['gitStrategy']) ) {
                updatedProject.setAttribute('build_git_strategy', expectedProject['gitStrategy'])
                different = true
            }
        }

        return (different) ? updatedProject : null
    }

    String getUpdateProjectJson(Project updatedProject) {
        String json = ''
        //if ( this.name != updatedVariable.name ) {
        //    if ( ! json.isEmpty() ) {
        //        json += ",\n"
        //    }
        //    json += "  \"name\": \"${updatedProject.name}\""
        //}
        if ( this.description != updatedProject.description ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"description\": \"${updatedProject.description}\""
        }
        //if ( this.url != updatedProject.url ) {
        //    if ( ! json.isEmpty() ) {
        //        json += ",\n"
        //    }
        //    json += "  \"web_url\": \"${updatedProject.url}\""
        //}
        if ( this.defaultBranch != updatedProject.defaultBranch ) {
            if ( ! json.isEmpty() ) {
                json += ",\n"
            }
            json += "  \"default_branch\": \"${updatedProject.defaultBranch}\""
        }
        //json += this.getUpdatedAttributeJson('path', updatedProject.getAttribute('path'), json)
        //json += this.getUpdatedAttributeJson('namespace_id', updatedProject.getAttribute('namespace_id'), json)
        //json += this.getUpdatedAttributeJson('namespace_name', updatedProject.getAttribute('namespace_name'), json)
        //json += this.getUpdatedAttributeJson('namespace_path', updatedProject.getAttribute('namespace_path'), json)
        //json += this.getUpdatedAttributeJson('import_status', updatedProject.getAttribute('import_status'), json)
        json += this.getUpdatedAttributeJson('merge_commit_template', updatedProject.getAttribute('merge_commit_template'), json)
        json += this.getUpdatedAttributeJson('squash_commit_template', updatedProject.getAttribute('squash_commit_template'), json)
        json += this.getUpdatedAttributeJson('squash_option', updatedProject.getAttribute('squash_option'), json)
        json += this.getUpdatedAttributeJson('only_allow_merge_if_pipeline_succeeds', updatedProject.getAttribute('only_allow_merge_if_pipeline_succeeds'), json, false)
        json += this.getUpdatedAttributeJson('remove_source_branch_after_merge', updatedProject.getAttribute('remove_source_branch_after_merge'), json, false)
        json += this.getUpdatedAttributeJson('ci_pipeline_variables_minimum_override_role', updatedProject.getAttribute('ci_pipeline_variables_minimum_override_role'), json)
        json += this.getUpdatedAttributeJson('build_git_strategy', updatedProject.getAttribute('build_git_strategy'), json)

        return "{\n${json}\n}"
    }}