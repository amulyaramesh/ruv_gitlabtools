package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container
import com.sf.asfcisetup.general.Context
import com.sf.asfcisetup.general.SFBackupRepositoryHandler
import com.sf.asfcisetup.general.SFHappySoupRepositoryHandler
import com.sf.asfcisetup.general.SFRepositoryHandler
import com.sf.asfcisetup.general.SFUnlockedPackagesOrgIndependentRepositoryHandler
import com.sf.asfcisetup.general.SFUnlockedPackagesOrgdependentRepositoryHandler
import com.sf.asfcisetup.general.SFUnlockedPackagesHappySoupRepositoryHandler
import com.sf.asfcitools.CI
import com.sf.asfcitools.ExecuteCommand
import com.sf.asfcitools.FileTools
import com.sf.asfcitools.Git
import com.sf.asfcitools.Output
import com.sf.asfcitools.Zipper
import groovy.json.JsonSlurper

/**
 * Class to provide CI-tool-specific functionality.
 */
class CISetup {

    static Map<String, SFRepositoryHandler> repositoryHandlers = new HashMap<>()
    static {
        CISetup.repositoryHandlers.put(SFHappySoupRepositoryHandler.sfProjectType, new SFHappySoupRepositoryHandler())
        CISetup.repositoryHandlers.put(SFUnlockedPackagesOrgIndependentRepositoryHandler.sfProjectType, new SFUnlockedPackagesOrgIndependentRepositoryHandler())
        CISetup.repositoryHandlers.put(SFUnlockedPackagesOrgdependentRepositoryHandler.sfProjectType, new SFUnlockedPackagesOrgdependentRepositoryHandler())
        CISetup.repositoryHandlers.put(SFUnlockedPackagesHappySoupRepositoryHandler.sfProjectType, new SFUnlockedPackagesHappySoupRepositoryHandler())
        CISetup.repositoryHandlers.put(SFBackupRepositoryHandler.sfProjectType, new SFBackupRepositoryHandler())
    }

    /**
     * Adds a project to the Docker container CI/CD token allow list.
     * @param dockerContainerProject
     * @param toAdd
     */
    static void addProjectCICDJobTokenInboundId(Project dockerContainerProject, Project toAdd) {
        //POST /projects/:id/job_token_scope/allowlist
        String method = 'POST'
        String apiUrl = "projects/${dockerContainerProject.id}/job_token_scope/allowlist"

        String bodyJson = """{
  "target_project_id": ${toAdd.id}
}"""
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to add project with id ${toAdd.id} to the Docker container project ${dockerContainerProject.id} CI/CD job token allow list.")
        }
    }

    /**
     * Create a project, clones it, initializes it, and adds some initial content and pushes.
     * @param group
     * @param expectedProjectName
     * @param expectedProject
     * @return
     */
    static Project createAndInitializeProject(Group group, String expectedProjectName, Map<String, Object> expectedProject) {
        String workingDir = Context.instance.env()['WORKINGDIR']
        String tempDir = Context.instance.env()['TEMPDIR']

        String repositoryPath = "${group.getAttribute('path')}/${expectedProjectName}"

        //Create project
        Project newProject = CISetup.createProject(group, expectedProjectName, expectedProject)

        //Initialize the content
        String initBranch = expectedProject['initBranch']
        String repositoryDir = FileTools.joinPath([tempDir, expectedProjectName])
        repositoryDir = repositoryDir.replaceAll("\\\\", '/')
        File repositoryFile = new File(repositoryDir)
        if(!repositoryFile.exists()) {
            repositoryFile.mkdirs()
        }
        ExecuteCommand.execCommandFail(repositoryDir, [Context.instance.jobConfig()['GIT_COMMAND'], 'config', '--global', '--add', 'safe.directory', repositoryDir], Context.instance.env())
        Output.logNormal("Initialize empty repository ${expectedProjectName} in ${repositoryDir}")
        Git.initEmptyRepository(Context.instance.ciConfig(), Context.instance.jobConfig(), Context.instance.env(), repositoryDir, repositoryPath)

        Output.logNormal("Provide content into repository ${expectedProjectName}")
        boolean changed = CISetup.provideRepositoryContent(expectedProjectName, expectedProject, newProject, workingDir, repositoryDir)

        if ( changed ) {
            Output.logNormal("Commit and push repository ${expectedProjectName}")
            Git.commitAndPush(Context.instance.ciConfig(), Context.instance.jobConfig(), Context.instance.env(), repositoryDir, repositoryPath, initBranch, 'Initialize ASFTools-related repository with content provided by the CI Setup package.')
        }

        String type = expectedProject['type']
        if ( null != type ) {
            SFRepositoryHandler repositoryHandler = repositoryHandlers.get(type)
            if ( null != repositoryHandler ) {
                repositoryHandler.createBranches(expectedProjectName, expectedProject, newProject, workingDir, repositoryDir)
            }
        }

        return newProject
    }

    /**
     * Create a branch protection
     * @param project
     * @param expectedBranchName
     * @param expectedBranchProtection
     * @return
     */
    static BranchProtections createBranchProtections(Project project, String expectedBranchName, Map<String, Object> expectedBranchProtection) {
        //POST /projects/:id/protected_branches
        String method = 'POST'
        String apiUrl = "projects/${project.id}/protected_branches"

        String bodyJson = BranchProtections.getCreateBranchProtectionJson(project, expectedBranchName, expectedBranchProtection)
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create branch protection for branch ${expectedBranchName} in project ${project.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        BranchProtections newBranchProtection = new BranchProtections(responseJson)
        return newBranchProtection
    }

    /**
     * Create a merge request approval rule
     * @param Projectproject
     * @param expectedApprovalRuleName
     * @param expectedApprovalRule
     * @param projectBranchProtections
     * @param projectAccessTokens
     * @return
     */
    static ApprovalRule createMergeRequestApprovalRule(Project project, String expectedApprovalRuleName, Map<String, Object> expectedApprovalRule, Map<String, BranchProtections> projectBranchProtections, List<ProjectAccessToken> projectAccessTokens) {
        //POST /projects/:id/approval_rules
        String method = 'POST'
        String apiUrl = "projects/${project.id}/approval_rules"

        String bodyJson = ApprovalRule.getCreateProjectApprovalRuleJson(project, expectedApprovalRuleName, expectedApprovalRule, projectBranchProtections, projectAccessTokens)
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create approval rule with name ${expectedApprovalRuleName} in project ${project.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        ApprovalRule newApprovalRule = new ApprovalRule(responseJson)
        return newApprovalRule
    }

    /**
     * Creates a project pipeline schedule
     * @param project
     * @param expectedPipelineScheduleDescription
     * @param expectedPipelineSchedule
     * @return
     */
    static PipelineSchedule createPipelineSchedule(Project project, String expectedPipelineScheduleDescription, Map<String, Object> expectedPipelineSchedule) {
        //POST /projects/:id/pipeline_schedules
        String method = 'POST'
        String apiUrl = "projects/${project.id}/pipeline_schedules"

        String bodyJson = PipelineSchedule.getCreatePipelineScheduleJson(expectedPipelineScheduleDescription, expectedPipelineSchedule)
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create project pipeline schedule with description ${expectedPipelineScheduleDescription} in project ${project.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        PipelineSchedule newPipelineSchedule = new PipelineSchedule(responseJson)

        return newPipelineSchedule
    }

    /**
     * Creates a project pipeline schedule
     * @param project
     * @param existingPipelineSchedule
     * @param expectedVariableKey
     * @param expectedVariable
     * @return
     */
    static PipelineScheduleVariable createPipelineScheduleVariable(project, PipelineSchedule existingPipelineSchedule, String expectedVariableKey, Map<String, Object> expectedVariable) {
        //POST /projects/:id/pipeline_schedules/:pipeline_schedule_id/variables
        String method = 'POST'
        String apiUrl = "projects/${project.id}/pipeline_schedules/${existingPipelineSchedule.id}/variables"

        String bodyJson = PipelineScheduleVariable.getCreatePipelineScheduleVariableJson(expectedVariableKey, expectedVariable)
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create project pipeline schedule variable with key ${expectedVariableKey} in pipeline schedule with description ${existingPipelineSchedule.description} in project ${project.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        PipelineScheduleVariable newVariable = new PipelineScheduleVariable(responseJson)

        return newVariable
    }

    /**
     * Creates a pipeline trigger token
     * @param project
     * @param expectedTokenDescription
     * @param expectedToken
     * @return
     */
    static PipelineTriggerToken createPipelineTriggerToken(Project project, String expectedTokenDescription, Map<String, Object> expectedToken) {
        //POST /projects/:id/triggers
        String method = 'POST'
        String apiUrl = "projects/${project.id}/triggers"

        String bodyJson = PipelineTriggerToken.getCreatePipelineTriggerTokenJson(project, expectedTokenDescription, expectedToken)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create pipeline trigger token with description ${expectedTokenDescription} in project with id ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        PipelineTriggerToken newToken = new PipelineTriggerToken(responseJson)
        return newToken
    }

    /**
     * Create a project.
     * @param groupName
     * @param expectedProjectName
     * @param expectedProject
     * @return
     */
    static Project createProject(Group group, String expectedProjectName, Map<String, Object> expectedProject) {
        //POST /projects
        String method = 'POST'
        String apiUrl = "projects"

        String bodyJson = Project.getCreateProjectJson(group, expectedProjectName, expectedProject)
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create project with name ${expectedProjectName} in group ${group.name}.")
        }

        //The ci_pipeline_variables_minimum_override_role setting seems to be not updated in the project.
        //Try it by a separate update request
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Project newProject = new Project(responseJson)
        if ( null != expectedProject['pipelineVariablesMinimumOverrideRole'] ) {
            Project updatedProject = new Project(newProject)
            updatedProject.setAttribute('ci_pipeline_variables_minimum_override_role', expectedProject['pipelineVariablesMinimumOverrideRole'])
            newProject = CISetup.updateProject(group, newProject, updatedProject)
        }
        return newProject
    }

    /**
     * Create a new project access token.
     * @param project
     * @param expectedTokenName
     * @param expectedToken
     * @return
     */
    static ProjectAccessToken createProjectAccessToken(Project project, String expectedTokenName, expectedToken) {
        //POST projects/:id/access_tokens
        String method = 'POST'
        String apiUrl = "projects/${project.id}/access_tokens"

        String bodyJson = ProjectAccessToken.getCreateProjectAccessTokenJson(expectedTokenName, expectedToken)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create project access token with name ${expectedTokenName} in project ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        ProjectAccessToken newToken = new ProjectAccessToken(responseJson)
        return newToken
    }

    /**
     * Create a branch
     * @param project
     * @param expectedBranchName
     * @param expectedBranch
     * @return
     */
    static Branch createProjectBranch(Project project, String expectedBranchName, Map<String, Object> expectedBranch) {
        //POST /projects/:id/repository/branches
        String method = 'POST'
        String apiUrl = "projects/${project.id}/repository/branches"

        String bodyJson = Branch.getCreateBranchJson(project, expectedBranchName, expectedBranch)
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create branch ${expectedBranchName} in project ${project.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Branch newBranch = new Branch(responseJson)
        return newBranch
    }

    /**
     * Creates a variable
     * @param groupOrProject
     * @param expectedVariableKey
     * @param expectedVariable
     * @return
     */
    static Variable createVariable(Container groupOrProject, String expectedVariableKey, Map<String, Object> expectedVariable) {
        //POST /groups/:id/variables/:key
        //POST /projects/:id/variables/:key
        String method = 'POST'
        String type = null
        String id = null
        if (groupOrProject instanceof Group) {
            type = 'groups'
            Group group = (Group) groupOrProject
            id = group.id
        }
        else {
            type = 'projects'
            Project project = (Project) groupOrProject
            id = project.id
        }
        String apiUrl = "${type}/${id}/variables"

        String bodyJson = Variable.getCreateVariableJson(groupOrProject, expectedVariableKey, expectedVariable)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create variable with key ${expectedVariableKey} in ${type} ${id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Variable newVariable = new Variable(responseJson)
        return newVariable
    }

    /**
     * Create a webhook.
     * @param project
     * @param ciToolsProject
     * @param pipelineTriggerToken
     * @param expectedWebhookName
     * @param expectedWebhook
     * @return
     */
    static Webhook createWebhook(Project project, Project ciToolsProject, PipelineTriggerToken pipelineTriggerToken, String expectedWebhookName, Map<String, Object> expectedWebhook) {
        //POST /projects/:id/hooks
        String method = 'POST'
        String apiUrl = "projects/${project.id}/hooks"

        String bodyJson = Webhook.getCreateWebhookJson(ciToolsProject, pipelineTriggerToken, expectedWebhookName, expectedWebhook)
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to create project web hook with name ${expectedWebhookName} in project ${project.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Webhook newWebhook = new Webhook(responseJson)

        //Set variables
        List<String> variableNames = Webhook.getUrlVariableNames(expectedWebhook['url'])
        variableNames.forEach(name -> {
            String value = Webhook.getUrlVariableValue(name, ciToolsProject, pipelineTriggerToken)

            //PUT /projects/:id/hooks/:hook_id/url_variables/:key
            method = 'PUT'
            apiUrl = "projects/${project.id}/hooks/${newWebhook.id}/url_variables/${name}"

            bodyJson = """{
  "value": "${value}"
}"""
            response = CI.executeRequest(Context.instance.ciConfig(),
                                         method,
                                         apiUrl,
                                         Context.instance.env(),
                                         bodyJson)
            if ( null == response ) {
                throw new RuntimeException("Failed to create project web hook with name ${expectedWebhookName} variable ${name} in project ${project.name}.")
            }
        })

        //Make sure the url with variables is used afterwards
        method = 'PUT'
        apiUrl = "projects/${project.id}/hooks/${newWebhook.id}"

        bodyJson = """{
  "url": "${expectedWebhook['url']}"
}"""
        response = CI.executeRequest(Context.instance.ciConfig(),
                                     method,
                                     apiUrl,
                                     Context.instance.env(),
                                     bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update project web hook with name ${expectedWebhookName} url in project ${project.name}.")
        }
        slurper = new JsonSlurper()
        responseJson = slurper.parseText(response.toString())
        newWebhook = new Webhook(responseJson)

        return newWebhook
    }

    /**
     * Deletes a pipeline schedule variable
     * @param project
     * @param existingPipelineSchedule
     * @param key
     */
    static void deletePipelineScheduleVariable(Project project, PipelineSchedule existingPipelineSchedule, String key) {
        //DELETE /projects/:id/pipeline_schedules/:pipeline_schedule_id/variables/:key
        String method = 'DELETE'
        String apiUrl = "projects/${project.id}/pipeline_schedules/${existingPipelineSchedule.id}/variables/${key}"

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env())
        if (null == response) {
            //throw new RuntimeException("Failed to delete project web hook with name ${existingWebhook.name} variable ${name} in project ${project.id}.")
            Output.logWarn("Failed to delete project pipeline schedule with name ${existingPipelineSchedule.description} variable ${key} in project ${project.id}.")
        }
    }

    ///**
    // * Ensures that a Docker registry exist.
    // * @param group
    // */
    //static DockerRegistry ensureDockerRegistryExist(Group group) {
    //    String dockerRegistryName = Context.instance.ciConfig()['settings']['DockerRegistry_Name']
    //    Output.logLevel3Section("Ensure that the Docker registry with name ${dockerRegistryName} exist.")
    //    String expectedDockerRegistryName = "${group.name}/${dockerRegistryName}"
    //    List<DockerRegistry> existingDockerRegistries = CISetup.getDockerRegistries(group)
    //    DockerRegistry existingDockerRegistry = existingDockerRegistries.find(dockerRegistry_ -> dockerRegistry_.path == expectedDockerRegistryName)
    //    if ( null != existingDockerRegistry ) {
    //        Output.logNormal("Found Docker registry ${existingDockerRegistry['path']}.")
    //    }
    //    else {
    //        Output.logNormal("There is no Docker registry with path ${expectedDockerRegistryName} in group ${group.name}. Fail.")
    //    }
    //
    //    return existingDockerRegistry
    //}

    /**
     * Ensures that a group exist.
     * If the group does not exist, an error is thrown as groups cannot be created in GitLab SaaS.
     */
    static Group ensureGroupExist() {
        String groupName = Context.instance.ciConfig()['settings']['CI_GroupName']
        Output.logLevel3Section("Ensure that group ${groupName} exist.")
        Group existingGroup = CISetup.getGroupByName(groupName)
        if ( null != existingGroup ) {
            Output.logNormal("Found group ${existingGroup['name']} with path ${existingGroup.getAttribute('path')}.")
        }
        else {
            throw new RuntimeException("There is no group with name ${groupName}. Fail.")
        }

        return existingGroup
    }

    /**
     * Ensure that a project access token exist in a projects
     * @param project
     * @param expectedTokenName
     * @param expectedToken
     * @param existingTokens
     * @return
     */
    static ProjectAccessToken ensureProjectAccessTokenExist(Project project, String expectedTokenName, Map<String, Object> expectedToken, List<ProjectAccessToken> existingTokens) {
        Output.logLevel3Section("Ensure project access token with name ${expectedTokenName} exists in project ${project.name}.")
        //Use the name to identify the token, despite the name is not unique!
        List<ProjectAccessToken> existingTokensWithName = existingTokens.findAll(token_ ->
            (token_.name == expectedTokenName) && (true == token_.active) && (false == token_.revoked)
        )
        if ( 1 == existingTokensWithName.size() ) {
            ProjectAccessToken existingToken = existingTokens[0]
            Output.logNormal("Found existing active not revoked project access tokens ${expectedTokenName} in project with ${project.name}.")
            ProjectAccessToken updatedToken = existingToken.getUpdatedProjectAccessToken(expectedTokenName, expectedToken)
            if ( null != updatedToken ) {
                Output.logNormal("The existing project access token ${expectedTokenName} in project ${project.name} must be updated. As tokens cannot be updated, and a new token is created, and the existing token is revoked.")
                //Project access tokens cannot be updated. Create a new one.
                //ProjectAccessToken newToken = CISetup.updateProjectAccessToken(project, existingToken, updatedToken)
                ProjectAccessToken newToken = CISetup.createProjectAccessToken(project, expectedTokenName, expectedToken)
                Output.logNormal("New token ${expectedTokenName} is created in project ${project.name} as replacement of a previous token with the same name.")
                CISetup.revokeProjectAccessToken(project, existingToken)
                Output.logNormal("Previous token ${expectedTokenName} has been revoked.")
                return newToken;
            }
            else {
                Output.logDebug("The existing project access token ${expectedTokenName} in project ${project.name} is up-to-date. Please note that the token value is unknown. References of this token (e.g. in variables) cannot be updated with the value.")
                return existingTokensWithName
            }
        }
        else
        if ( 0 == existingTokensWithName.size() ) {
            Output.logNormal("There is no token ${expectedTokenName} in project ${project.name}. Create a new one.")
            ProjectAccessToken newToken = CISetup.createProjectAccessToken(project, expectedTokenName, expectedToken)
            Output.logNormal("New token ${expectedTokenName} is created in project ${project.name}.")
            return newToken
        }
        else {
            Output.logWarn("Found multiple existing active not revoked project access tokens ${expectedTokenName} in project with ${project.name}. But which one is used right now? Please remove all unused tokens and keep max. 1 token with that name, or handle them manually.")
            return null
        }
    }

    /**
     * Ensure that project access tokens exist in a project
     * @param project
     * @return
     */
    static List<ProjectAccessToken> ensureProjectAccessTokensExist(Project project) {
        Map<String, Map<String, Object>> expectedTokens = Context.instance.ciConfig()['projectaccesstokens'][project.name]
        List<ProjectAccessToken> allTokens = new ArrayList<>()
        if ( null != expectedTokens ) {
            Output.logLevel3Section("Ensure project access tokens exist in project ${project.name}.")
            List<ProjectAccessToken> existingTokens = CISetup.getProjectAccessTokens(project)
            expectedTokens.each(expectedTokenEntry -> {
                String expectedTokenName = expectedTokenEntry.key
                Map<String, Object> expectedToken = expectedTokenEntry.value
                ProjectAccessToken token = CISetup.ensureProjectAccessTokenExist(project, expectedTokenName, expectedToken, existingTokens)
                if ( null != token ) {
                    allTokens.add(token)
                }
            })
        }
        return allTokens
    }

    /**
     * Ensure that project access tokens exist in all projects
     * @param allProjects
     * @return
     */
    static Map<String, List<ProjectAccessToken>> ensureProjectAccessTokensExist(List<Project> allProjects) {
        Map<String, List<ProjectAccessToken>> allProjectAccessTokens = new HashMap<>()

        allProjects.each(project -> {
            List<ProjectAccessToken> projectAccessTokens = CISetup.ensureProjectAccessTokensExist(project)
            allProjectAccessTokens.put(project.name, projectAccessTokens)
        })

        return allProjectAccessTokens
    }

    /**
     * Ensures that the approval rules exist in a project.
     * @param project
     * @param branchProtections
     * @param projectAccessTokens
     * @return
     */
    static void ensureProjectMergeRequestApprovalRulesExist(Project project, Map<String, Map<String, BranchProtections>> projectBranchProtections, List<ProjectAccessToken> projectAccessTokens) {
        Map<String, Object> expectedApprovalRules = Context.instance.ciConfig()['approvalRules'][project.name]
        Map<String, ApprovalRule> allApprovalRules = new HashMap<>()
        if ( null != expectedApprovalRules ) {
            Output.logLevel3Section("Ensure project approval rules exist in project ${project.name}.")
            Map<String, ApprovalRule> existingApprovalRules = CISetup.getMergeRequestApprovalRules(project)
            expectedApprovalRules.each(expectedApprovalRuleEntry -> {
                String expectedApprovalRuleName = expectedApprovalRuleEntry.key
                Map<String, Object> expectedApprovalRule = expectedApprovalRuleEntry.value
                Output.logLevel3Section("Ensure project approval rule with name ${expectedApprovalRuleName} exists in project ${project.name}.")
                ApprovalRule existingApprovalRule = existingApprovalRules.get(expectedApprovalRuleName)
                if ( null != existingApprovalRule ) {
                    Output.logNormal("Found existing approval rule ${expectedApprovalRuleName} in project with ${project.name}. Reuse this.")
                    ApprovalRule updatedApprovalRule = existingApprovalRule.getUpdatedApprovalRule(expectedApprovalRuleName, expectedApprovalRule, projectBranchProtections, projectAccessTokens)
                    if ( null != updatedApprovalRule ) {
                        Output.logNormal("The existing approval rule ${expectedApprovalRuleName} in project ${project.name} must be updated.")
                        ApprovalRule newApprovalRule = CISetup.updateMergeRequestApprovalRule(project, existingApprovalRule, updatedApprovalRule)
                        allApprovalRules.put(newApprovalRule.name, newApprovalRule)
                    }
                    else {
                        Output.logDebug("The existing approval rule ${expectedApprovalRuleName} in project ${project.name} is up-to-date.")
                        allApprovalRules.put(existingApprovalRule.name, existingApprovalRule)
                    }
                }
                else {
                    Output.logNormal("There is no approval rule ${expectedApprovalRuleName} in project ${project.name}. Create a new one.")
                    ApprovalRule newApprovalRule = CISetup.createMergeRequestApprovalRule(project, expectedApprovalRuleName, expectedApprovalRule, projectBranchProtections, projectAccessTokens)
                    allApprovalRules.put(newApprovalRule.name, newApprovalRule)
                    Output.logNormal("New approval rule ${expectedApprovalRuleName} is created in project ${project.name}.")
                }
            })
        }
    }

    /**
     * Ensures that the approval rules exist in all projects.
     * @param allProjects
     * @param allBranchProtections
     * @return
     */
    static void ensureProjectMergeRequestApprovalRulesExist(List<Project> allProjects, Map<String, Map<String, BranchProtections>> allBranchProtections, Map<String, List<ProjectAccessToken>> allAccessTokens) {
        allProjects.each(project -> {
            Map<String, BranchProtections> projectBranchProtections = allBranchProtections.get(project.name)
            List<ProjectAccessToken> projectAccessTokens = allAccessTokens.get(project.name)
            ensureProjectMergeRequestApprovalRulesExist(project, projectBranchProtections, projectAccessTokens)
        })
    }

    /**
     * Ensures that the approval settings are correct in a project.
     * @param project
     * @return
     */
    static void ensureProjectMergeRequestApprovalSettingsAreCorrect(Project project) {
        Map<String, Object> expectedApprovalSettings = Context.instance.ciConfig()['approvalSetting'][project.name]
        if ( null != expectedApprovalSettings ) {
            Output.logLevel3Section("Ensure project approval settings are correct in project ${project.name}.")
            ApprovalSettings existingApprovalSettings = CISetup.getMergeRequestApprovalSettings(project)
            ApprovalSettings updatedApprovalSettings = existingApprovalSettings.getUpdatedApprovalSettings(expectedApprovalSettings)
            if (null != updatedApprovalSettings) {
                Output.logNormal("The merge request approval settings in project ${project.name} do not match. Update them.")
                CISetup.updateMergeRequestApprovalSettings(project, existingApprovalSettings, updatedApprovalSettings)
            }
            else {
                Output.logNormal("The merge request approval settings in project ${project.name} are up-to-date.")
            }
        }
    }

    /**
     * Ensures that the approval settings are correct in all projects.
     * @param projects
     * @return
     */
    static void ensureProjectMergeRequestApprovalSettingsAreCorrect(List<Project> allProjects) {
        allProjects.each(project -> {
            ensureProjectMergeRequestApprovalSettingsAreCorrect(project)
        })
    }

    /**
     * Ensure that a branch exist in a project
     * @param project
     * @param expectedBranchName
     * @param expectedBranch
     * @param existingBranches
     * @return
     */
    static Branch ensureProjectBranchExist(Project project, String expectedBranchName, Map<String, Object> expectedBranch, List<Branch> existingBranches) {
        Output.logLevel3Section("Ensure project branch with name ${expectedBranchName} exists in project ${project.name}.")
        Branch existingBranch = existingBranches.find(branch_ -> branch_.name == expectedBranchName)
        if ( null != existingBranch ) {
            Output.logNormal("Found existing branch ${expectedBranchName} in project ${project.name}. Reuse this.")
            Branch updatedBranch = existingBranch.getUpdatedBranch(expectedBranchName, expectedBranch)
            if ( null != updatedBranch ) {
                throw new RuntimeException("The existing branch ${expectedBranchName} in project ${project.name} is different from the expected branch, but branches cannot be updated.")
                //Output.logNormal("The existing branch ${expectedBranchName} in project ${project.name} must be updated.")
                //Branches cannot be updated, but (un-) protected.
                //Branch newBranch = CISetup.updateBranch(project, existingBranch, updatedBranch)
                //allBranches.add(newBranch)
            }
            else {
                Output.logDebug("The existing branch ${expectedBranchName} in project ${project.name} is up-to-date.")
                return existingBranch
            }
        }
        else {
            Output.logNormal("There is no branch ${expectedBranchName} in project ${project.name}. Create a new one.")
            Branch newBranch = CISetup.createProjectBranch(project, expectedBranchName, expectedBranch)
            Output.logNormal("New branch ${expectedBranchName} is created in project ${project.name}.")
            return newBranch
        }
    }

    /**
     * Ensure that project branches exist in a project
     * @param project
     * @return
     */
    static List<Branch> ensureProjectBranchesExist(Project project) {
        Map<String, Map<String, Object>> expectedBranches = Context.instance.ciConfig()['branches'][project.name]
        List<Branch> allBranches = new ArrayList<>()
        if ( null != expectedBranches ) {
            Output.logLevel3Section("Ensure project branches exist in project ${project.name}.")
            List<Branch> existingBranches = CISetup.getProjectBranches(project)
            expectedBranches.each(expectedBranchEntry -> {
                String expectedBranchName = expectedBranchEntry.key
                Map<String, Object> expectedBranch = expectedBranchEntry.value
                Branch branch = CISetup.ensureProjectBranchExist(project, expectedBranchName, expectedBranch, existingBranches)
                allBranches.add(branch)
            })
        }
        return allBranches
    }

    /**
     * Ensure that project branches exist in all projects
     * @param allProjects
     * @return
     */
    static Map<String, List<Branch>> ensureProjectBranchesExist(List<Project> allProjects) {
        Map<String, List<Branch>> allProjectBranches = new HashMap<>()

        allProjects.each(project -> {
            List<Branch> projectBranches = CISetup.ensureProjectBranchesExist(project)
            allProjectBranches.put(project.name, projectBranches)
        })

        return allProjectBranches
    }

    /**
     * Ensure that all branch protections exist in a project.
     * @param project
     * @return
     */
    static Map<String, BranchProtections> ensureProjectBranchProtectionsExist(Project project) {
        List<BranchProtections> existingBranchProtections = CISetup.getBranchProtections(project)
        Map<String, Object> expectedBranchProtections = Context.instance.ciConfig()['branchProtections'][project.name]
        Map<String, List<BranchProtections>> allBranchProtections = new HashMap<>()

        expectedBranchProtections.each(expectedBranchProtectionEntry -> {
            String expectedBranchName = expectedBranchProtectionEntry.key
            Map<String, Object> expectedBranchProtection = expectedBranchProtectionEntry.value

            Output.logLevel3Section("Ensure project branch protection for branch ${expectedBranchName} exists in project ${project.name}.")
            BranchProtections existingBranchProtection = existingBranchProtections.find(branchProtection_ ->
                ((branchProtection_.name == expectedBranchName) && ((null == branchProtection_.inherit) || (false == branchProtection_.inherit)))
            )
            BranchProtections newBranchProtection = null
            if ( null != existingBranchProtection ) {
                Output.logNormal("Found existing branch protect for branch ${expectedBranchName} in project ${project.id}. Reuse this.")
                BranchProtections updatedBranchProtection = existingBranchProtection.getUpdatedBranchProtection(expectedBranchName, expectedBranchProtection)
                if ( null != updatedBranchProtection ) {
                    Output.logNormal("The existing branch protection for branch ${expectedBranchName} in project ${project.name} must be updated.")
                    newBranchProtection = CISetup.updateBranchProtections(project, expectedBranchName, existingBranchProtections, updatedBranchProtection)
                }
                else {
                    Output.logDebug("The existing branch protection for branch ${expectedBranchName} in project ${project.name} is up-to-date.")
                    newBranchProtection = existingBranchProtection
                }
            }
            else {
                Output.logNormal("There is no branch protection for branch ${expectedBranchName} in project. Create a new one.")
                newBranchProtection = CISetup.createBranchProtections(project, expectedBranchName, expectedBranchProtection)
            }

            allBranchProtections.put(expectedBranchName, newBranchProtection)
        })
        return allBranchProtections
    }

    static Map<String, Map<String, BranchProtections>> ensureProjectBranchProtectionsExist(List<Project> allProjects) {
        Map<String, Map<String, BranchProtections>> allProjectBranchProtections = new HashMap<>()

        allProjects.each(project -> {
            Map<String, BranchProtections> projectBranchProtections = CISetup.ensureProjectBranchProtectionsExist(project)
            allProjectBranchProtections.put(project.name, projectBranchProtections)
        })

        return allProjectBranchProtections
    }

    /**
     * Ensures that the projects have the correct default branch.
     * @param group
     * @param project
     */
    static Project ensureProjectDefaultBranchesAreCorrect(Group group, Project project) {
        Map<String, Object> expectedProject = Context.instance.ciConfig()['projects'][project.name]
        if ( null != expectedProject ) {
            String defaultBranch = expectedProject['defaultBranch']
            if ( (null != defaultBranch) && (defaultBranch != project.defaultBranch) ) {
                Output.logLevel3Section("Ensure project with name ${project.name} uses branch ${defaultBranch} as default branch.")
                Project updatedProject = new Project(project)
                updatedProject.defaultBranch = defaultBranch
                Project newProject = CISetup.updateProject(group, project, updatedProject)
                return newProject
            }
        }
        return project
    }

    /**
     * Ensures that the projects have the correct default branch.
     * @param group
     * @param allProjects
     */
    static List<Project> ensureProjectDefaultBranchesAreCorrect(Group group, List<Project> allProjects) {
        List<Project> allProjects_ = new ArrayList<>()
        allProjects.each(project -> {
            Project newProject = ensureProjectDefaultBranchesAreCorrect(group, project)
            allProjects_.add(newProject)
        })
        return allProjects_
    }

    /**
     * Ensures that the dockercontainer project CI/CD job token inbound list contains a SF project.
     * @param dockerContainerProject
     * @param toAdd
     */
    static void ensureProjectCICDJobTokenInboundIsCorrect(Project dockerContainerProject, Project toAdd) {
        List<String> allowedProjectIds = CISetup.getProjectCICDJobTokenInboundIds(dockerContainerProject)
        if ( ! allowedProjectIds.contains(toAdd.id) ) {
            CISetup.addProjectCICDJobTokenInboundId(dockerContainerProject, toAdd)
        }
    }

    /**
     * Ensures that the dockercontainer project CI/CD job token inbound list contains all SF projects.
     * @param group
     * @param allProjects
     */
    static void ensureProjectCICDJobTokenInboundIsCorrect(List<Project> allProjects) {
        //Find the dockercontainer project
        Map<String, Object> expectedProjects = Context.instance.ciConfig()['projects']
        Project dockerContainerProject = null
        expectedProjects.each(expectedProjectEntry -> {
            String expectedProjectName = expectedProjectEntry.key
            Map<String, Object> expectedProject = expectedProjectEntry.value
            if ( 'docker' == expectedProject['type'] ) {
                String dockerContainerProjectName = expectedProjectName
                dockerContainerProject = allProjects.find(project_-> project_.name == dockerContainerProjectName)
                if ( null == dockerContainerProject ) {
                    throw new RuntimeException("Could not find project with the Docker container. This project is needed to update the CI/CD job token inbound projects.")
                }
                Output.logLevel3Section("Found project with name ${dockerContainerProjectName} as docker container project.")
            }
        })

        if ( null != dockerContainerProject ) {
            //Now add all SF projects to the docker container project
            allProjects.each(project -> {
                Map<String, Object> expectedProject = expectedProjects[project.name]
                if ((null != expectedProject['type']) && ((String) expectedProject['type']).startsWith('sfproject-')) {
                    CISetup.ensureProjectCICDJobTokenInboundIsCorrect(dockerContainerProject, project)
                }
            })
        }
        else {
            Output.logWarn("Could not find any Docker project. Skip adding other projects as inbound for the Docker container CICD job token.")
        }
    }

    /**
     * Ensures that all projects exist.
     * The project repository will be initialized using a initialization branch.
     * Other branches are created later.
     * @param group
     * @return
     */
    static List<Project> ensureProjectsExist(Group group) {
        List<Project> existingProjects = CISetup.getProjects(group)
        Map<String, Object> expectedProjects = Context.instance.ciConfig()['projects']
        List<Project> allProjects = new ArrayList<>()
        expectedProjects.each(expectedProjectEntry -> {
            String expectedProjectName = expectedProjectEntry.key
            Map<String, Object> expectedProject = expectedProjectEntry.value
            Output.logLevel3Section("Ensure project with name ${expectedProjectName} exists in group ${group.name}.")
            Project existingProject = existingProjects.find(project_ -> project_.name == expectedProjectName)
            if ( null != existingProject ) {
                Output.logNormal("Found existing project with name ${expectedProjectName}. Reuse this.")
                Project updatedProject = existingProject.getUpdatedProject(expectedProjectName, expectedProject)
                if ( null != updatedProject ) {
                    Output.logNormal("The existing project with name ${expectedProjectName} must be updated.")
                    Project newProject = CISetup.updateProject(group, existingProject, updatedProject)
                    allProjects.add(newProject)
                }
                else {
                    Output.logDebug("The existing project with name ${expectedProjectName} is up-to-date.")
                    allProjects.add(existingProject)
                }
            }
            else {
                Output.logNormal("There is no project with name ${expectedProjectName} in group ${group.name}. Create a new one, or fork one.")
                if ( null == expectedProject['forkFrom'] ) {
                    Output.logNormal("Create a new project ${expectedProjectName}.")
                    Project newProject = CISetup.createAndInitializeProject(group, expectedProjectName, expectedProject)
                    allProjects.add(newProject)
                    Output.logNormal("New project with name ${expectedProjectName} is created in group ${group.name}. The Id is ${newProject.id}, and the Url is ${newProject.url}.")
                }
                else {
                    String forkFrom = expectedProject['forkFrom']
                    Output.logNormal("Fork the project ${expectedProject['forkFrom']} into ${expectedProjectName}.")
                    Project newProject = CISetup.forkAndInitializeProject(group, expectedProjectName, expectedProject)
                    allProjects.add(newProject)
                    Output.logNormal("New project with name ${expectedProjectName} has been forked from ${forkFrom} in group ${group.name}. The Id is ${newProject.id}, and the Url is ${newProject.url}.")
                }
            }
        })

        return allProjects
    }

    /**
     * Ensures that all project pipeline schedules exist in one project.
     * @param allProjects
     * @return
     */
    static List<PipelineSchedule> ensureProjectPipelineSchedulesExist(Project project) {
        List<PipelineSchedule> existingPipelineSchedules = CISetup.getPipelineSchedules(project)
        Map<String, Object> expectedPipelineSchedules = Context.instance.ciConfig()['pipelineSchedules'][project.name]
        List<PipelineSchedule> allPipelineSchedules = new ArrayList<>()

        expectedPipelineSchedules.each(expectedPipelineSchedulesEntry -> {
            String expectedPipelineScheduleDescription = expectedPipelineSchedulesEntry.key
            Map<String, Object> expectedPipelineSchedule = expectedPipelineSchedulesEntry.value

            Output.logLevel3Section("Ensure pipeline schedule with name ${expectedPipelineScheduleDescription} exists in project ${project.name}.")
            PipelineSchedule existingPipelineSchedule = existingPipelineSchedules.find(schedule_ -> schedule_.description == expectedPipelineScheduleDescription)
            if ( null != existingPipelineSchedule ) {
                Output.logNormal("Found existing pipeline schedule with name ${expectedPipelineScheduleDescription} in project with Id ${project.id}. Reuse this.")
                PipelineSchedule updatedPipelineSchedule = existingPipelineSchedule.getUpdatedPipelineSchedule(expectedPipelineScheduleDescription, expectedPipelineSchedule)
                if ( null != updatedPipelineSchedule ) {
                    Output.logNormal("The existing pipeline schedule with name ${expectedPipelineScheduleDescription} must be updated.")
                    PipelineSchedule newPipelineSchedule = CISetup.updatePipelineSchedule(project, existingPipelineSchedule, updatedPipelineSchedule)
                    newPipelineSchedule = CISetup.ensureProjectPipelineSchedulesVariablesExist(project, newPipelineSchedule, expectedPipelineSchedule)
                    allPipelineSchedules.add(newPipelineSchedule)
                }
                else {
                    Output.logDebug("The existing pipeline schedule with name ${expectedPipelineScheduleDescription} is up-to-date.")
                    PipelineSchedule newPipelineSchedule = CISetup.ensureProjectPipelineSchedulesVariablesExist(project, existingPipelineSchedule, expectedPipelineSchedule)
                    allPipelineSchedules.add(newPipelineSchedule)
                }
            }
            else {
                Output.logNormal("There is no pipeline schedule with name ${expectedPipelineScheduleDescription} in project with id ${project.id}. Create a new one.")
                PipelineSchedule newPipelineSchedule = CISetup.createPipelineSchedule(project, expectedPipelineScheduleDescription, expectedPipelineSchedule)
                newPipelineSchedule = CISetup.ensureProjectPipelineSchedulesVariablesExist(project, newPipelineSchedule, expectedPipelineSchedule)
                allPipelineSchedules.add(newPipelineSchedule)
            }
        })
        return allPipelineSchedules
    }

    /**
     * Ensures that all project pipeline schedules exist.
     * @param allProjects
     * @return
     */
    static Map<String, List<PipelineSchedule>> ensureProjectPipelineSchedulesExist(List<Project> allProjects) {
        Map<String, List<PipelineSchedule>> allProjectPipelineSchedules = new HashMap<>()
        allProjects.forEach(project -> {
            List<PipelineSchedule> projectPipelineSchedules = CISetup.ensureProjectPipelineSchedulesExist(project)
            allProjectPipelineSchedules.put(project.name, projectPipelineSchedules)
        })
        return allProjectPipelineSchedules
    }

    /**
     * Ensures that all pipeline schedule variables exist
     * @param project
     * @param existingPipelineSchedule
     * @param expectedPipelineSchedule
     * @return
     */
    static PipelineSchedule ensureProjectPipelineSchedulesVariablesExist(Project project, PipelineSchedule existingPipelineSchedule, Map<String, Object> expectedPipelineSchedule) {
        Map<String, Object> expectedVariables = expectedPipelineSchedule['variables']

        //First delete all variables that are no longer needed
        if ( null != existingPipelineSchedule.variables ) {
            existingPipelineSchedule.variables.forEach(existingVariable -> {
                Map<String, Object> expectedVariable = expectedVariables[existingVariable.key]
                if ( null == expectedVariable ) {
                    //Delete this variable as it is no longer needed
                    Output.logNormal("Delete existing pipeline schedule variable with key ${existingVariable.key} in pipeline schedule with ${existingPipelineSchedule.description} in project with Id ${project.id}. Reuse this.")
                    CISetup.deletePipelineScheduleVariable(project, existingPipelineSchedule, existingVariable.key)
                }
            })
        }

        //All remaining variables are still in use, but some more might be required
        if ( null != expectedVariables ) {
            expectedVariables.each { expectedVariableEntry -> {
                String expectedVariableKey = expectedVariableEntry.key
                Map<String, Object> expectedVariable = expectedVariableEntry.value

                PipelineScheduleVariable existingVariable = existingPipelineSchedule.variables.find(variable_ -> variable_.key == expectedVariableKey)
                if ( null != existingVariable ) {
                    Output.logNormal("Found existing pipeline schedule variable with key ${expectedVariableKey} in pipeline schedule with description ${existingPipelineSchedule.description} in project with Id ${project.id}. Reuse this.")
                    PipelineScheduleVariable updatedVariable = existingVariable.getUpdatedPipelineScheduleVariable(expectedVariableKey, expectedVariable)
                    if ( null != updatedVariable ) {
                        Output.logNormal("The existing pipeline schedule variable with key ${expectedVariableKey} in pipeline schedule with description ${existingPipelineSchedule.description} in project with Id ${project.id} must be updated.")
                        CISetup.updatePipelineScheduleVariable(project, existingPipelineSchedule, existingVariable, updatedVariable)
                    }
                    else {
                        Output.logDebug("The existing pipeline schedule variable with key ${expectedVariableKey} in pipeline schedule with description ${existingPipelineSchedule.description} in project with id ${project.id} is up-to-date.")
                    }
                }
                else {
                    Output.logNormal("There is no pipeline schedule variable with key ${expectedVariableKey} in pipeline schedule with description ${existingPipelineSchedule.description} in project with id ${project.id}. Create a new one.")
                    CISetup.createPipelineScheduleVariable(project, existingPipelineSchedule, expectedVariableKey, expectedVariable)
                }
            }}
        }

        PipelineSchedule newPipelineSchedule = CISetup.getPipelineScheduleById(project, existingPipelineSchedule.id)

        return newPipelineSchedule
    }

    /**
     * Ensures that all project pipeline trigger tokens exist.
     * @param allProjects
     * @return
     */
    static List<PipelineTriggerToken> ensureProjectPipelineTriggerTokensExist(Project project) {
        List<PipelineTriggerToken> existingTokens = CISetup.getPipelineTriggerTokens(project)
        Map<String, Object> expectedTokens = Context.instance.ciConfig()['pipelineTriggerTokens'][project.name]
        List<PipelineTriggerToken> allTokens = new ArrayList<>()

        expectedTokens.each(expectedTokenEntry -> {
            String expectedTokenDescription = expectedTokenEntry.key
            Map<String, Object> expectedToken = expectedTokenEntry.value

            Output.logLevel3Section("Ensure pipeline trigger token with description ${expectedTokenDescription} exists in project ${project.name}.")
            PipelineTriggerToken existingToken = existingTokens.find(token_ -> token_.description == expectedTokenDescription)
            if ( null != existingToken ) {
                Output.logNormal("Found existing token with description ${expectedTokenDescription} in project with Id ${project.id}. Reuse this.")
                allTokens.add(existingToken)
            }
            else {
                Output.logNormal("There is no pipeline trigger token with description ${expectedTokenDescription} in project with id ${project.id}. Create a new one.")
                PipelineTriggerToken newToken = CISetup.createPipelineTriggerToken(project, expectedTokenDescription, expectedToken)
                allTokens.add(newToken)
            }
        })
        return allTokens
    }

    /**
     * Ensures that all project variables exist.
     * @param allProjects
     * @return
     */
    static Map<String, List<PipelineTriggerToken>> ensureProjectPipelineTriggerTokensExist(List<Project> allProjects) {
        Map<String, List<PipelineTriggerToken>> allProjectTokens = new HashMap<>()
        allProjects.forEach(project -> {
            List<PipelineTriggerToken> projectTokens = CISetup.ensureProjectPipelineTriggerTokensExist(project)
            allProjectTokens.put(project.name, projectTokens)
        })
        return allProjectTokens
    }

    /**
     * Ensures that all project variables exist.
     * @param allProjects
     * @return
     */
    static Map<String, List<Variable>> ensureProjectVariablesExist(List<Project> allProjects) {
        Map<String, List<Variable>> allProjectVariables = new HashMap<>()
        allProjects.forEach(project -> {
            List<Variable> projectVariables = CISetup.ensureVariablesExist(project)
            allProjectVariables.put(project.name, projectVariables)
        })
        return allProjectVariables
    }

    /**
     * Ensures that all webhooks in one project exist.
     * @param project
     * @param ciToolsProject
     * @param pipelineTriggerToken
     * @return
     */
    static List<Webhook> ensureProjectWebhookExists(Project project, Project ciToolsProject, PipelineTriggerToken pipelineTriggerToken) {
        List<Webhook> existingWebhooks = CISetup.getWebhooks(project)
        Map<String, Object> expectedWebhooks = Context.instance.ciConfig()['webhooks'][project.name]
        List<Webhook> allWebHooks = new ArrayList<>()

        if ( null != expectedWebhooks ) {
            expectedWebhooks.each(expectedWebhookEntry -> {
                String expectedWebhookName = expectedWebhookEntry.key
                Map<String, Object> expectedWebhook = expectedWebhookEntry.value
                Output.logLevel3Section("Ensure project web hook with name ${expectedWebhookName} exists in project ${project.name}.")
                Webhook existingWebhook = existingWebhooks.find(webhook_ -> webhook_.name == expectedWebhookName)
                if ( null != existingWebhook ) {
                    Output.logNormal("Found existing project web hook with name ${expectedWebhookName} in project ${project.name}. Reuse this.")
                    Webhook updatedWebhook = existingWebhook.getUpdatedWebhook(expectedWebhookName, expectedWebhook)
                    if ( null != updatedWebhook ) {
                        Output.logNormal("The existing project web hook with name ${expectedWebhookName} in project ${project.name} must be updated.")
                        Webhook newWebhook = CISetup.updateWebhook(project, ciToolsProject, pipelineTriggerToken, existingWebhook, updatedWebhook)
                        allWebHooks.add(newWebhook)
                    }
                    else {
                        Output.logDebug("The existing project web hook with name ${expectedWebhookName} in project ${project.name} is up-to-date.")
                        allWebHooks.add(existingWebhook)
                    }
                }
                else {
                    Output.logNormal("There is no project web hook with name ${expectedWebhookName} in project ${project.name}. Create a new one.")
                    Webhook newWebhook = CISetup.createWebhook(project, ciToolsProject, pipelineTriggerToken, expectedWebhookName, expectedWebhook)
                    allWebHooks.add(newWebhook)
                    Output.logNormal("New project web hook with name ${expectedWebhookName} is created in project ${project.name}. The Id is ${newWebhook.id}.")
                }
            })
        }

        return allWebHooks
    }

    /**
     * Ensures that all project webhooks exist.
     * @param allProjects
     * @param allProjectPipelineTriggerTokens
     * @return
     */
    static Map<String, List<Webhook>> ensureProjectWebhookExists(List<Project> allProjects, Map<String, List<PipelineTriggerToken>> allProjectPipelineTriggerTokens) {
        String ciToolsProjectName = Context.instance.ciConfig()['settings']['CITools_RepositoryName']
        Project ciToolsProject = allProjects.find(project_ -> project_.name == ciToolsProjectName)
        Map<String, List<Webhook>> allProjectWebhooks = new HashMap<>()
        if ( null == ciToolsProject ) {
            throw new RuntimeException("Could not find a project with name ${ciToolsProjectName}. This project must exist to configure webhooks.")
        }
        allProjects.forEach(project -> {
            Map<String, Object> expectedWebhooks = Context.instance.ciConfig()['webhooks'][project.name]
            if ( (null != expectedWebhooks) && (! expectedWebhooks.isEmpty()) ) {

                //Find the pipeline trigger token for this project.
                List<PipelineTriggerToken> allProjectTokens = allProjectPipelineTriggerTokens.get(ciToolsProject.name)
                PipelineTriggerToken pipelineTriggerToken = null
                String expectedTokenDescription = Context.instance.ciConfig()['settings']['CITools_PipelineTriggerTokenDescription']
                if ( null != allProjectTokens ) {
                    pipelineTriggerToken = allProjectTokens.find(token_ -> token_.description == expectedTokenDescription)
                }
                if ( null == pipelineTriggerToken ) {
                    throw new RuntimeException("Could not find a project pipeline trigger token with description ${expectedTokenDescription}. This token must exist to configure webhooks.")
                }

                List<Webhook> projectWebhooks = CISetup.ensureProjectWebhookExists(project, ciToolsProject, pipelineTriggerToken)
                allProjectWebhooks.put(project.name, projectWebhooks)
            }
        })

        return allProjectWebhooks
    }

    /**
     * Ensures that all variables exist in the group or project
     * @param groupOrProject
     * @return
     */
    static List<Variable> ensureVariablesExist(Container groupOrProject) {
        List<Variable> existingVariables = null
        String type
        String name
        if (groupOrProject instanceof Group) {
            Group group = (Group) groupOrProject
            existingVariables = CISetup.getVariables(group)
            type = 'group'
            name = group.name
        }
        else {
            Project project = (Project) groupOrProject
            existingVariables = CISetup.getVariables(project)
            type = 'project'
            name = project.name
        }

        List<Variable> allVariables = new ArrayList<>()

        Map<String, Object> expectedVariables = Context.instance.ciConfig()['variables']
        expectedVariables.each(expectedVariableEntry -> {
            String expectedVariableKey = expectedVariableEntry.key
            Map<String, Object> expectedVariable = expectedVariableEntry.value

            if ( (('group' == type) && (null == expectedVariable['project'])) ||
                 (('project' == type) && (name == expectedVariable['project'])) ) {
                Output.logLevel3Section("Ensure variable with key ${expectedVariableKey} exists in ${type} ${name}.")
                Variable existingVariable = existingVariables.find(variable_ -> variable_.key == expectedVariableKey)
                if ( null != existingVariable ) {
                    Output.logNormal("Found existing variable with key ${expectedVariableKey} in ${type} ${name}. Reuse this.")
                    Variable updatedVariable = existingVariable.getUpdatedVariable(expectedVariableKey, expectedVariable)
                    if ( null != updatedVariable ) {
                        Output.logNormal("The existing variable with key ${expectedVariableKey} in ${type} ${name} must be updated.")
                        Variable newVariable = CISetup.updateVariable(groupOrProject, existingVariable, updatedVariable)
                        allVariables.add(newVariable)
                    }
                    else {
                        Output.logDebug("The existing variable with key ${expectedVariableKey} in ${type} ${name} is up-to-date.")
                        allVariables.add(existingVariable)
                    }
                }
                else {
                    Output.logNormal("There is no variabe with key ${expectedVariableKey} in ${type} ${name}. Create a new one.")
                    Variable newVariable = CISetup.createVariable(groupOrProject, expectedVariableKey, expectedVariable)
                    allVariables.add(newVariable)
                }
            }
        })

        return allVariables
    }

    /**
     * Forks a project.
     * @param group
     * @param expectedProjectName
     * @param expectedProject
     * @return
     */
    static Project forkProject(Group group, String expectedProjectName, Map<String, Object> expectedProject) {
        //Find out information from repository to fork
        String forkFrom = expectedProject['forkFrom']
        String[] forkFromParts = forkFrom.split(/[\\\/]/)
        String forkFromGroupName = forkFromParts[0]
        String forkFromProjectName = forkFromParts[1]
        String forkFromBranch = expectedProject['forkFromBranch']

        ////Get group that contains the project to fork
        //Group forkFromGroup = CISetup.getGroupByName(forkFromGroupName)

        //Get project to fork from
        Project forkFromProject = CISetup.getProjectByName(forkFromGroupName, forkFromProjectName)

        //POST /projects:id/fork
        String method = 'POST'
        String apiUrl = "projects/${forkFromProject.id}/fork"

        String bodyJson = Project.getForkProjectJson(group, expectedProjectName, expectedProject, forkFromBranch)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to fork project with name ${expectedProjectName} from fork '${forkFromGroupName}/${forkFromProjectName}'in group ${group.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Project newProject = new Project(responseJson)

        //Wait until the fork has been completed
        boolean finished = false
        while (! finished ) {
            newProject = CISetup.getProjectByName(group.name, newProject.name)
            finished = ('finished' == newProject.getAttribute('import_status'))
        }

        return newProject
    }

    /**
     * Forks a project, clones it, adds some initial content and pushes.
     * @param group
     * @param expectedProjectName
     * @param expectedProjectName
     * @return
     */
    static Project forkAndInitializeProject(Group group, String expectedProjectName, Map<String, Object> expectedProject) {
        String forkFrom = expectedProject['forkFrom']

        if ( null != forkFrom ) {
            String workingDir = Context.instance.env()['WORKINGDIR']
            String tempDir = Context.instance.env()['TEMPDIR']

            String repositoryPath = "${group.getAttribute('path')}/${expectedProjectName}"

            //Created forked project
            Project newProject = CISetup.forkProject(group, expectedProjectName, expectedProject)

            //Initialize the content
            String repositoryDir = FileTools.joinPath([tempDir, expectedProjectName])
            repositoryDir = repositoryDir.replaceAll("\\\\", '/')
            File repositoryDirFile = new File(repositoryDir)
            if(!repositoryDirFile.exists()) {
                repositoryDirFile.mkdirs()
            }
            String initBranch = expectedProject['initBranch']
            initBranch = initBranch.replace('refs/heads/', '')
            ExecuteCommand.execCommandFail(repositoryDir, [Context.instance.jobConfig()['GIT_COMMAND'], 'config', '--global', '--add', 'safe.directory', repositoryDir], Context.instance.env())

            Output.logNormal("Checkout repository ${expectedProjectName} into ${repositoryDir}")
            Git.checkout(Context.instance.ciConfig(), Context.instance.jobConfig(), Context.instance.env(), repositoryDir, repositoryPath, initBranch)

            Output.logNormal("Provide content into repository ${expectedProjectName}")
            boolean changed = CISetup.provideRepositoryContent(expectedProjectName, expectedProject, newProject, workingDir, repositoryDir)

            if ( changed ) {
                Output.logNormal("Commit and push repository ${expectedProjectName}")
                Git.commitAndPushIfChanged(Context.instance.ciConfig(), Context.instance.jobConfig(), Context.instance.env(), repositoryDir, repositoryPath, expectedProject['defaultBranch'], 'Update new ASFTools-related repository fork with content provided by the CI Setup package.')
            }

            String type = expectedProject['type']
            if ( null != type ) {
                SFRepositoryHandler repositoryHandler = repositoryHandlers.get(type)
                if ( null != repositoryHandler ) {
                    repositoryHandler.createBranches(expectedProjectName, expectedProject, newProject, workingDir, repositoryDir)
                }
            }

            return newProject
        }

        return null
    }

    //static List<DockerRegistry> getDockerRegistries(Group group) {
    //    //GET /api/v4/groups/:id/registry/repositories
    //    String method = 'GET'
    //    boolean finished = false
    //    List<DockerRegistry> dockerRegistries = new ArrayList<>()
    //    int page = 1
    //    while ( ! finished ) {
    //        String apiUrl = "api/v4/groups/${group.id}/registry/repositories?per_page=100&page=${page}"
    //        String response = CI.executeRequest(Context.instance.ciConfig(),
    //                                            method,
    //                                            apiUrl,
    //                                            Context.instance.env(),
    //                                            null)
    //        if ( null == response ) {
    //            throw new RuntimeException("Failed to get existing Docker registries in group with id ${group.id}.")
    //        }
    //        JsonSlurper slurper = new JsonSlurper()
    //        Object responseJson = slurper.parseText(response.toString())
    //        int length = 0
    //        responseJson.each { dockerRegistryJson -> {
    //            DockerRegistry dockerRegistry = new DockerRegistry(dockerRegistryJson['id'].toString(), dockerRegistryJson['name'], dockerRegistryJson['description'], dockerRegistryJson['web_url'])
    //            dockerRegistries.add(dockerRegistry)
    //            length++
    //        }}
    //        finished = (100 > length)
    //    }
    //    return dockerRegistries
    //}

    /**
     * Gets all branch protections of a project
     * @param project
     * @return
     */
    static List<BranchProtections> getBranchProtections(Project project) {
        //GET /projects/:id/protected_branches
        String method = 'GET'
        boolean finished = false
        List<BranchProtections> branchProtections = new ArrayList<>()
        int page = 1
        while ( ! finished ) {
            String apiUrl = "projects/${project.id}/protected_branches?per_page=100&page=${page}"
            String response = CI.executeRequest(Context.instance.ciConfig(),
                                                method,
                                                apiUrl,
                                                Context.instance.env(),
                                                null)
            if ( null == response ) {
                throw new RuntimeException("Failed to get existing branch protections in project with id ${project.id}.")
            }
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            int length = 0
            responseJson.each { branchProtectionJson -> {
                BranchProtections branchProtection = new BranchProtections(branchProtectionJson)
                branchProtections.add(branchProtection)
                length++
            }}
            finished = (100 > length)
        }
        return branchProtections
    }

    /**
     * Gets all branches of a project
     * @param project
     * @return
     */
    static List<Branch> getProjectBranches(Project project) {
        //GET /projects/:id/repository/branches
        String method = 'GET'
        boolean finished = false
        List<Branch> branches = new ArrayList<>()
        int page = 1
        while ( ! finished ) {
            String apiUrl = "projects/${project.id}/repository/branches?per_page=100&page=${page}"
            String response = CI.executeRequest(Context.instance.ciConfig(),
                                                method,
                                                apiUrl,
                                                Context.instance.env(),
                                                null)
            if ( null == response ) {
                throw new RuntimeException("Failed to get existing branches in project with id ${project.id}.")
            }
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            int length = 0
            responseJson.each { branchJson -> {
                Branch branch = new Branch(branchJson)
                branches.add(branch)
                length++
            }}
            finished = (100 > length)
        }
        return branches
    }

    /**
     * Gets the Ids of all projects contained in the CI/CD job token inbound list
     * @param project
     * @return
     */
    static List<String> getProjectCICDJobTokenInboundIds(Project project) {
        //GET /projects/:id/job_token_scope/allowlist
        String method = 'GET'
        boolean finished = false
        List<String> ids = new ArrayList<>()
        int page = 1
        while ( ! finished ) {
            String apiUrl = "projects/${project.id}/job_token_scope/allowlist?per_page=100&page=${page}"
            String response = CI.executeRequest(Context.instance.ciConfig(),
                                                method,
                                                apiUrl,
                                                Context.instance.env(),
                                                null)
            if ( null == response ) {
                throw new RuntimeException("Failed to get CI/CD job token allow list in project with id ${project.id}.")
            }
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            int length = 0
            responseJson.each { allowJson -> {
                ids.add(allowJson['id'].toString())
                length++
            }}
            finished = (100 > length)
        }
        return ids
    }

    /**
     * Get a group by its name.
     * @param groupName
     * @return
     */
    static Group getGroupByName(String groupName) {
        //GET /groups?search=foobar
        String method = 'GET'
        String apiUrl = "groups?search=${groupName.replace(' ', '%20')}"
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get existing group with name ${groupName}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Group group = null
        responseJson.each { groupJson -> {
            if ( groupName == groupJson['name']) {
                group = new Group(groupJson)
            }
        }}
        return group
    }

    /**
     * Gets all merge request approval rules.
     * @param project
     * @return
     */
    static Map<String, ApprovalRule> getMergeRequestApprovalRules(Project project) {
        //GET /projects/:id/approval_rules
        String method = 'GET'
        String apiUrl = "projects/${project.id}/approval_rules"
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get merge request approval rules in project ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Map<String, ApprovalRule> approvalRules = new HashMap<>()
        responseJson.each { approvalRuleJson -> {
            if ( 'regular' == approvalRuleJson['rule_type'] ) {
                ApprovalRule approvalRule = new ApprovalRule(approvalRuleJson)
                approvalRules.put(approvalRule.name, approvalRule)
            }
        }}
        return approvalRules
    }

    /**
     * Gets the approval settings of a project.
     * TODO: The difference between approval settings and the approval configuration
     * (https://docs.gitlab.com/api/merge_request_approvals/#retrieve-approval-configuration-for-a-project)
     * is unclear.
     * @param project
     * @return
     */
    static ApprovalSettings getMergeRequestApprovalSettings(Project project) {
        //GET /projects/:id/merge_request_approval_setting
        String method = 'GET'
        String apiUrl = "projects/${project.id}/merge_request_approval_setting"
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get merge request approval settings in project ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        ApprovalSettings settings = new ApprovalSettings(responseJson)
        return settings
    }

    /**
     * Get all pipeline trigger token in a project.
     * @param project
     * @return
     */
    static List<PipelineSchedule> getPipelineSchedules(Project project) {
        //Get all schedules, but the variables are not provided by this request.
        //GET /projects/:id/pipeline_schedules
        String method = 'GET'
        boolean finished = false
        List<PipelineTriggerToken> tokens = new ArrayList<>()
        int page = 1
        List<Integer> pipelineScheduleIds = new ArrayList<>()
        while ( ! finished ) {
            String apiUrl = "projects/${project.id}/pipeline_schedules?per_page=100&page=${page}"
            String response = CI.executeRequest(Context.instance.ciConfig(),
                                                method,
                                                apiUrl,
                                                Context.instance.env(),
                                                null)
            if ( null == response ) {
                throw new RuntimeException("Failed to get existing pipeline schedules in project with id ${project.id}.")
            }
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            int length = 0
            responseJson.each { pipelineScheduleJson -> {
                pipelineScheduleIds.add(pipelineScheduleJson['id'])
                length++
            }}
            finished = (100 > length)
        }

        //Get details for each pipeline schedule
        //GET /projects/:id/pipeline_schedules/:pipeline_schedule_id
        method = 'GET'
        List<PipelineSchedule> pipelineSchedules = new ArrayList<>()
        pipelineScheduleIds.forEach (pipelineScheduleId -> {
            PipelineSchedule pipelineSchedule = CISetup.getPipelineScheduleById(project, pipelineScheduleId.toString())
            pipelineSchedules.add(pipelineSchedule)
        })
        return pipelineSchedules
    }

    /**
     * Get a pipeline schedule in a project.
     * @param project
     * @param pipelineScheduleId
     * @return
     */
    static PipelineSchedule getPipelineScheduleById(Project project, String pipelineScheduleId) {
        //GET /projects/:id/pipeline_schedules/:pipeline_schedule_id
        String method = 'GET'
        List<PipelineSchedule> pipelineSchedules = new ArrayList<>()
        String apiUrl = "projects/${project.id}/pipeline_schedules/${pipelineScheduleId}"
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get existing pipeline schedule with id ${pipelineScheduleId} in project with id ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        PipelineSchedule pipelineSchedule = new PipelineSchedule(responseJson)
        return pipelineSchedule
    }

    /**
     * Get all pipeline trigger token in a project.
     * @param project
     * @return
     */
    static List<PipelineTriggerToken> getPipelineTriggerTokens(Project project) {
        //GET /projects/:id/triggers
        String method = 'GET'
        boolean finished = false
        List<PipelineTriggerToken> tokens = new ArrayList<>()
        int page = 1
        while ( ! finished ) {
            String apiUrl = "projects/${project.id}/triggers?per_page=100&page=${page}"
            String response = CI.executeRequest(Context.instance.ciConfig(),
                                                method,
                                                apiUrl,
                                                Context.instance.env(),
                                                null)
            if ( null == response ) {
                throw new RuntimeException("Failed to get existing pipeline trigger token in project with id ${project.id}.")
            }
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            int length = 0
            responseJson.each { tokenJson -> {
                PipelineTriggerToken token = new PipelineTriggerToken(tokenJson)
                tokens.add(token)
                length++
            }}
            finished = (100 > length)
        }
        return tokens
    }

    /**
     * Gets all project access tokens
     * @param project
     * @return
     */
    static List<ProjectAccessToken> getProjectAccessTokens(Project project) {
        //GET projects/:id/access_tokens?state=active
        String method = 'GET'
        String apiUrl = "projects/${project.id}/access_tokens?state=active&revoked=false"
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get project access tokens in project ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        List<ProjectAccessToken> accessTokens = new ArrayList<>()
        responseJson.each { tokenJson -> {
            ProjectAccessToken token = new ProjectAccessToken(tokenJson)
            accessTokens.add(token)
        }}
        return accessTokens
    }

    /**
     * Get a repository by its name.
     * @param groupName
     * @param projectName
     * @return
     */
    static Project getProjectByName(String groupName, String projectName) {
        //GET /projects?search=foobar
        String method = 'GET'
        String apiUrl = "projects?search=${projectName.replace(' ', '%20')}"
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get existing project with name ${projectName}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Project project = null
        responseJson.each { projectJson -> {
            if ( (projectName == projectJson['name'] && (groupName == projectJson['namespace']['name']) )) {
                project = new Project(projectJson)
            }
        }}
        return project
    }

    /**
     * Get all projects in a group.
     * @param group
     * @return
     */
    static List<Project> getProjects(Group group) {
        //GET /groups/:id/projects
        String method = 'GET'
        boolean finished = false
        List<Project> projects = new ArrayList<>()
        int page = 1
        while ( ! finished ) {
            String apiUrl = "groups/${group.id}/projects?per_page=100&page=${page}"
            String response = CI.executeRequest(Context.instance.ciConfig(),
                                                method,
                                                apiUrl,
                                                Context.instance.env(),
                                                null)
            if ( null == response ) {
                throw new RuntimeException("Failed to get existing projects in group with id ${group.id}.")
            }
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            int length = 0
            responseJson.each { projectJson -> {
                Project project = new Project(projectJson)
                projects.add(project)
                length++
            }}
            finished = (100 > length)
        }
        return projects
    }

    /**
     * Get a user by name
     * @param userName
     * @return
     */
    static User getUserByName(String userName) {
        //GET users?username=:username
        String method = 'GET'
        String apiUrl = "users?username=${userName}"
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get existing user with name ${userName}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        User user = null
        responseJson.each { userJson -> {
            if ( (userName == userJson['username'] && ('active' == userJson['state']) ) && (false == userJson['locked']) ) {
                user = new User(userJson)
            }
        }}
        return user
    }

    /**
     * Get all variables in a group or project.
     * @param groupOrProject
     * @return
     */
    static List<Variable> getVariables(Container groupOrProject) {
        //GET /groups/:id/variables
        //GET /projects/:id/variables
        String method = 'GET'
        boolean finished = false
        List<Variable> variables = new ArrayList<>()
        int page = 1
        while ( ! finished ) {
            String typeS = null
            String typeP = null
            String id = null
            if (groupOrProject instanceof Group) {
                typeS = 'group'
                typeP = 'groups'
                Group group = (Group) groupOrProject
                id = group.id
            }
            else {
                typeS = 'project'
                typeP = 'projects'
                Project project = (Project) groupOrProject
                id = project.id
            }
            String apiUrl = "${typeP}/${id}/variables?per_page=100&page=${page}"
            String response = CI.executeRequest(Context.instance.ciConfig(),
                                                method,
                                                apiUrl,
                                                Context.instance.env(),
                                                null)
            if ( null == response ) {
                throw new RuntimeException("Failed to get existing variables in ${typeS} with id ${id}.")
            }
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            int length = 0
            responseJson.each { variableJson -> {
                Variable variable = new Variable(variableJson)
                variables.add(variable)
                length++
            }}
            finished = (100 > length)
        }
        return variables
    }

    /**
     * Gets a webhook in a project by name
     * @param project
     * @param webhookId
     * @return
     */
    static Webhook getWebhookById(Project project, String webhookId) {
        //GET /projects/:id/hooks/:hook_id
        String method = 'GET'
        String apiUrl = "projects/${project.id}/hooks/${webhookId}"
        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            null)
        if ( null == response ) {
            throw new RuntimeException("Failed to get existing web hook with name ${webhookId} in project ${project.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Webhook webhook = new Webhook(responseJson)
        return webhook
    }
    /**
     * Gets all webhooks in a project.
     * The hooks do not contain variable values, only the url.
     * @param project
     * @return
     */
    static List<Webhook> getWebhooks(Project project) {
        //GET /projects/:id/hooks
        String method = 'GET'
        boolean finished = false
        List<Webhook> webhooks = new ArrayList<>()
        int page = 1
        while ( ! finished ) {
            String apiUrl = "projects/${project.id}/hooks?per_page=100&page=${page}"
            String response = CI.executeRequest(Context.instance.ciConfig(),
                                                method,
                                                apiUrl,
                                                Context.instance.env(),
                                                null)
            if ( null == response ) {
                throw new RuntimeException("Failed to get existing web hooks in project with id ${project.id}.")
            }
            JsonSlurper slurper = new JsonSlurper()
            Object responseJson = slurper.parseText(response.toString())
            int length = 0
            responseJson.each { webhookJson -> {
                Webhook webhook = new Webhook(webhookJson)
                webhooks.add(webhook)
                length++
            }}
            finished = (100 > length)
        }
        return webhooks

    }

    /**
     * Copies content into a new repository.
     * @param expectedProjectName
     * @param expectedProject
     * @param newProject
     * @param workingDir
     * @param repositoryDir
     */
    static boolean provideRepositoryContent(String expectedProjectName, Map<String, Object> expectedProject, Project newProject, String workingDir, String repositoryDir) {
        String sfProjectName = expectedProject['sfProjectName']
        Map<String, String> env = Context.instance.env()

        boolean changed = false
        String extractArchives = expectedProject['extractArchives']
        if (null != extractArchives) {
            extractArchives.trim().split(/\s*[;,]\s*/).each { extractArchive ->
                Output.logNormal("Extracting archive ${extractArchive} to ${repositoryDir}")
                String source = FileTools.joinPath([workingDir, extractArchive])
                String target = FileTools.joinPath([repositoryDir])
                changed = (Zipper.unzip(source, target) || changed)
            }
        }

        String copyFiles = expectedProject['copyFiles']
        if (null != copyFiles) {
            copyFiles.trim().split(/\s*[;,]\s*/).each { copyFile ->
                Output.logNormal("Copy file ${copyFile} into ${repositoryDir}")
                String source = FileTools.joinPath([workingDir, copyFile])
                String target = FileTools.joinPath([repositoryDir, copyFile])
                changed = (FileTools.copyFile(source, target) || changed)
            }
        }

        String extractTemplateArchives = expectedProject['extractTemplateArchives']
        if (null != extractTemplateArchives) {
            Map<String, Object> settings = Context.instance.ciConfig()['settings']
            //TODO: Check this
            settings.putAll(expectedProject)
            settings.put("SF_Project_Name", sfProjectName)
            extractTemplateArchives.trim().split(/\s*[;,]\s*/).each { extractTemplateArchive ->
                Output.logNormal("Extracting template archive ${extractTemplateArchive} to ${repositoryDir}")
                String source = FileTools.joinPath([workingDir, extractTemplateArchive])
                String target = FileTools.joinPath([repositoryDir])
                changed = (Zipper.unzipTemplateArchive(source, target, settings, env) || changed)
            }
        }

        String copyTemplateFiles = expectedProject['copyTemplateFiles']
        if (null != copyTemplateFiles) {
            Map<String, Object> settings = Context.instance.ciConfig()['settings']
            copyTemplateFiles.trim().split(/\s*[;,]\s*/).each { copyTemplateFile ->
                Output.logNormal("Copy template file ${copyTemplateFile} into ${repositoryDir}")
                String source = FileTools.joinPath([workingDir, copyTemplateFile])
                String target = FileTools.joinPath([repositoryDir, copyTemplateFile])
                FileTools.copyFile(source, target)

                Output.logDebug("Resolve variables in template file ${target}")
                File targetFile = new File(target)
                String content = targetFile.getText('UTF-8')
                //TODO: Check this
                settings.putAll(expectedProject)
                settings.put("SF_Project_Name", sfProjectName)
                content = FileTools.resolveVariables(content, settings, env)

                targetFile.withWriter { writer ->
                    writer << content
                }
                changed = true
            }
        }

        String type = expectedProject['type']
        if ( null != type ) {
            SFRepositoryHandler repositoryHandler = repositoryHandlers.get(type)
            if ( null != repositoryHandler ) {
                repositoryHandler.renameSFProject(expectedProjectName, expectedProject, newProject, workingDir, repositoryDir)
                repositoryHandler.cloneASFDXOrgSpecConfigFiles(expectedProjectName, expectedProject, newProject, workingDir, repositoryDir)
                repositoryHandler.createForceApp(expectedProjectName, expectedProject, newProject, workingDir, repositoryDir)
                changed = true
            }
        }

        return changed
    }

    /**
     * Revoke an existing project access token.
     * @param project
     * @param accessToken
     */
    static void revokeProjectAccessToken(Project project, ProjectAccessToken accessToken) {
        //DELETE projects/:id/access_tokens/:token_id
        String method = 'DELETE'
        String apiUrl = "projects/${project.id}/access_tokens/${accessToken.id}"

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env())
        if ( null == response ) {
            throw new RuntimeException("Failed to revoke project access token with name ${accessToken.name} and Id ${accessToken.id} in project ${project.name}.")
        }
    }

    /**
     * Executes the setup steps.
     */
    static void runSetup() {
        Output.logLevel2Section('Ensure that the group exists. If not fail.')
        Group group = CISetup.ensureGroupExist()

        //TODO: The Docker registry seems to be auto-created when pushing an image. There is no Rest interfaces. Check this.
        //Output.logLevel2Section('Ensure that the Docker registry exists.')
        //DockerRegistry dockerRegistry = CISetup.ensureDockerRegistryExist(group)

        Output.logLevel2Section('Ensure that the group variables exist.')
        List<Variable> allGroupVariables = CISetup.ensureVariablesExist(group)

        Output.logLevel2Section('Ensure that the projects exist.')
        List<Project> allProjects = CISetup.ensureProjectsExist(group)

        Output.logLevel2Section('Ensure that the dockercontainer project job token inbound allow list contains the SF projects.')
        CISetup.ensureProjectCICDJobTokenInboundIsCorrect(allProjects)

        Output.logLevel2Section('Ensure that the project branches exist.')
        Map<String, List<Branch>> allBranches = CISetup.ensureProjectBranchesExist(allProjects)

        Output.logLevel2Section('Ensure that the project default branches are correct.')
        allProjects = CISetup.ensureProjectDefaultBranchesAreCorrect(group, allProjects)

        Output.logLevel2Section('Ensure that the project access tokens exist.')
        Map<String, List<ProjectAccessToken>> allProjectAccessTokens = CISetup.ensureProjectAccessTokensExist(allProjects)

        Output.logLevel2Section('Ensure that the project branch protections exist.')
        Map<String, Map<String, BranchProtections>> allBranchProtections = CISetup.ensureProjectBranchProtectionsExist(allProjects)

        if ( Context.instance.supportsMergeRequestApprovals() ) {
            //TODO: Not yet tested as of license limitations
            Output.logLevel2Section('Ensure that the projects approval setting are correct.')
            CISetup.ensureProjectMergeRequestApprovalSettingsAreCorrect(allProjects)

            //TODO: Not yet tested as of license limitations
            Output.logLevel2Section('Ensure that the projects approval rules exist.')
            CISetup.ensureProjectMergeRequestApprovalRulesExist(allProjects, allBranchProtections, allProjectAccessTokens)
        }
        else {
            Output.logLevel2Section('Merge request approvals.')
            Output.logWarn("Skip merge request approval settings and approval rules when they are not supported (${Context.instance.ciConfig()['settings']['CI_Edition']}).")
        }

        Output.logLevel2Section('Ensure that the pipeline trigger tokens exist.')
        Map<String, List<PipelineTriggerToken>> allProjectPipelineTriggerTokens = CISetup.ensureProjectPipelineTriggerTokensExist(allProjects)

        Output.logLevel2Section('Update group variable that reference a pipeline trigger token.')
        CISetup.updatePipelineTriggerTokenVariablesInGroup(group, allGroupVariables, allProjectPipelineTriggerTokens)

        Output.logLevel2Section('Ensure that the project variables exist.')
        Map<String, List<Variable>> allProjectVariables = CISetup.ensureProjectVariablesExist(allProjects)

        Output.logLevel2Section('Update project variable that reference a project access token.')
        CISetup.updateProjectAccessTokenVariablesInProject(allProjects, allProjectVariables, allProjectAccessTokens)

        Output.logLevel2Section('Ensure that the project webhook exist.')
        Map<String, List<Webhook>> allProjectWebhooks = CISetup.ensureProjectWebhookExists(allProjects, allProjectPipelineTriggerTokens)

        Output.logLevel2Section('Ensure that the project pipeline schedules exist.')
        Map<String, List<PipelineSchedule>> allProjectPipelineSchedules = CISetup.ensureProjectPipelineSchedulesExist(allProjects)

        //TODO: Define the branch name template in the repository, but how to do that?
    }

    /**
     * Update a branch protection.
     * @param project
     * @param branchName
     * @param existingBranch
     * @param updatedBranch
     * @return
     */
    static BranchProtections updateBranchProtections(Project project, String branchName, BranchProtections existingBranchProtections, BranchProtections updatedBranchProtections) {
        //PATCH /projects/:id/protected_branches/:name
        String method = 'PATCH'
        String apiUrl = "projects/${project.id}/protected_branches/${branchName}"

        String bodyJson = existingBranchProtections.getUpdateBranchProtectionsJson(updatedBranchProtections)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update branch protection for branch ${branchName} in project ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        BranchProtections newBranchProtections = new BranchProtections(responseJson)
        return newBranchProtections
    }

    /**
     * Updates merge request approval settings
     * @param group
     * @param existingApprovalRule
     * @param updatedApproval
     * @return
     */
    static ApprovalRule updateMergeRequestApprovalRule(Project existingProject, ApprovalRule existingApprovalRule, ApprovalRule updatedApprovalRule) {
        //PUT /projects/:id/approval_rules/:approval_rule_id
        String method = 'PUT'
        String apiUrl = "projects/${existingProject.id}/approval_rules/${existingApprovalRule.id}"

        String bodyJson = existingApprovalRule.getUpdateApprovalRuleJson(updatedApprovalRule)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update merge request approval rule ${existingApprovalRule.name} in project with name ${existingProject.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        ApprovalRule newApprovalRule = new ApprovalRule(responseJson)
        return newApprovalRule
    }

    /**
     * Updates merge request approval settings
     * @param group
     * @param existingApprovalSettings
     * @param updatedApprovalSettings
     * @return
     */
    static ApprovalSettings updateMergeRequestApprovalSettings(Project existingProject, ApprovalSettings existingApprovalSettings, ApprovalSettings updatedApprovalSettings) {
        //PUT /projects/:id/merge_request_approval_setting
        String method = 'PUT'
        String apiUrl = "projects/${existingProject.id}/merge_request_approval_setting"

        String bodyJson = existingApprovalSettings.getUpdateApprovalSettingsJson(updatedApprovalSettings)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update merge request approval settings in project with name ${existingProject.name}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        ApprovalSettings newApprovalSettings = new ApprovalSettings(responseJson)
        return newApprovalSettings
    }

    /**
     * Updates a pipeline schedule
     * @param project
     * @param existingPipelineSchedule
     * @param updatedPipelineSchedule
     * @return
     */
    static PipelineSchedule updatePipelineSchedule(Project project, PipelineSchedule existingPipelineSchedule, PipelineSchedule updatedPipelineSchedule) {
        //First take the ownership of the schedule
        //POST /projects/:id/pipeline_schedules/:pipeline_schedule_id/take_ownership
        String method = 'POST'
        String apiUrl = "projects/${project.id}/pipeline_schedules/${existingPipelineSchedule.id}/take_ownership"

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env())
        if ( null == response ) {
            throw new RuntimeException("Failed to get ownership of project pipeline schedule with description ${existingPipelineSchedule.description} in project with id ${project.id}.")
        }

        //Update the schedule
        //PUT /projects/:id/pipeline_schedules/:pipeline_schedule_id
        method = 'PUT'
        apiUrl = "projects/${project.id}/pipeline_schedules/${existingPipelineSchedule.id}"

        String bodyJson = existingPipelineSchedule.getUpdatePipelineScheduleJson(updatedPipelineSchedule)

        response = CI.executeRequest(Context.instance.ciConfig(),
                                     method,
                                     apiUrl,
                                     Context.instance.env(),
                                     bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update project pipeline schedule with description ${existingPipelineSchedule.description} in project with id ${project.id}.")
        }
        //JsonSlurper slurper = new JsonSlurper()
        //Object responseJson = slurper.parseText(response.toString())
        //PipelineSchedule newPipelineSchedule = new PipelineSchedule(responseJson)
        PipelineSchedule newPipelineSchedule = CISetup.getPipelineScheduleById(project, existingPipelineSchedule.id)

        return newPipelineSchedule
    }

    /**
     * Updates a pipeline schedule variable
     * @param project
     * @param existingPipelineSchedule
     * @param existingVariable
     * @param updatedVariable
     * @return
     */
    static PipelineScheduleVariable updatePipelineScheduleVariable(Project project, PipelineSchedule existingPipelineSchedule, PipelineScheduleVariable existingVariable, PipelineScheduleVariable updatedVariable) {
        //PUT /projects/:id/pipeline_schedules/:pipeline_schedule_id/variables/:key
        String method = 'PUT'
        String apiUrl = "projects/${project.id}/pipeline_schedules/${existingPipelineSchedule.id}/variables/${existingVariable.key}"

        String bodyJson = existingVariable.getUpdatePipelineScheduleVariableJson(updatedVariable)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update project pipeline schedule variable with key ${existingVariable.key} in pipeline schedule with description ${existingPipelineSchedule.description} in project with id ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        PipelineScheduleVariable newVariable = new PipelineScheduleVariable(responseJson)
        return newVariable
    }

    /**
     * Update all token variables in a group with the values of pipeline trigger tokens.
     * @param group
     * @param allGroupVariables
     * @param allProjectPipelineTriggerTokens
     */
    static void updatePipelineTriggerTokenVariablesInGroup(Group group, List<Variable> allGroupVariables, Map<String, List<PipelineTriggerToken>> allProjectPipelineTriggerTokens) {
        //Iterate through all pipeline trigger tokens
        allProjectPipelineTriggerTokens.keySet().forEach(projectName -> {
            List<PipelineTriggerToken> pipelineTriggerTokens = allProjectPipelineTriggerTokens.get(projectName)
            pipelineTriggerTokens.forEach(pipelineTriggerToken -> {
                String variableKey = "${pipelineTriggerToken.description.toUpperCase()}_${projectName.toLowerCase()}"
                Variable tokenVariable = allGroupVariables.find(variable_ -> variable_.key == variableKey)
                if ( null != tokenVariable ) {
                    if ( tokenVariable.value != pipelineTriggerToken.token ) {
                        Output.logLevel3Section("Update token variable with key ${tokenVariable.key} in group with id ${group.id} with value of token with description ${pipelineTriggerToken.description} found in project with name ${projectName}.")
                        Variable updatedVariable = new Variable(tokenVariable)
                        updatedVariable.value = pipelineTriggerToken.token
                        CISetup.updateVariable(group, tokenVariable, updatedVariable)
                    }
                }
            })
        })
    }

    /**
     * Updates a project
     * @param group
     * @param existingProject
     * @param updatedProject
     * @return
     */
    static Project updateProject(Group group, Project existingProject, Project updatedProject) {
        //PUT /projects/:id
        String method = 'PUT'
        String apiUrl = "projects/${existingProject.id}"

        String bodyJson = existingProject.getUpdateProjectJson(updatedProject)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update project with name ${existingProject.name} in group with id ${group.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Project newProject = new Project(responseJson)
        return newProject
    }

    /**
     * Update all project access token variables in a project with the values of project access tokens.
     * @param allProjects
     * @param allVariables
     * @param allProjectAccessTokens
     */
    static void updateProjectAccessTokenVariablesInProject(List<Project> allProjects, Map<String, List<Variable>> allVariables, Map<String, List<ProjectAccessToken>> allProjectAccessTokens) {
        //Iterate through all project access tokens
        allProjectAccessTokens.keySet().forEach(projectName -> {
            Project project = allProjects.find(project_ -> project_.name == projectName)
            List<ProjectAccessToken> projectAccessTokens = allProjectAccessTokens.get(projectName)
            List<Variable> variables = allVariables.get(projectName)
            if ( null != projectAccessTokens ) {
                projectAccessTokens.forEach(projectAccessToken -> {
                    String variableKey = "${projectAccessToken.name.toUpperCase()}_CRED_TOKEN"
                    Variable tokenVariable = variables.find(variable_ -> variable_.key == variableKey)
                    if (null != tokenVariable) {
                        if ( null != projectAccessToken.token ) {
                            if (tokenVariable.value != projectAccessToken.token) {
                                Output.logLevel3Section("Update project access token variable with key ${tokenVariable.key} in project with id ${project.id} with value of recently created token with name ${projectAccessToken.name}.")
                                Variable updatedVariable = new Variable(tokenVariable)
                                updatedVariable.value = projectAccessToken.token
                                CISetup.updateVariable(project, tokenVariable, updatedVariable)
                            }
                            else {
                                Output.logNormal("Project access token ariable with key ${tokenVariable.key} in project with id ${project.id} is already up-to-date with token with name ${projectAccessToken.name}.")
                            }
                        }
                        else {
                            Output.logWarn("The project access token variable with key ${tokenVariable.key} in project with id ${project.id} exists. But the token with name ${projectAccessToken.name} has not been created by this setup run, so the token value is unknown, and it cannot be checked if the token in that variable is correct.")
                        }
                    }
                })
            }
        })
    }

    /**
     * Updates a variable
     * @param groupOrProject
     * @param existingVariable
     * @param expectedVariable
     * @return
     */
    static Variable updateVariable(Container groupOrProject, Variable existingVariable, Variable updatedVariable) {
        //PUT /groups/:id/variables/:key
        //PUT /projects/:id/variables/:key
        String method = 'PUT'
        String type = null
        String id = null
        if (groupOrProject instanceof Group) {
            type = 'groups'
            Group group = (Group) groupOrProject
            id = group.id
        }
        else {
            type = 'projects'
            Project project = (Project) groupOrProject
            id = project.id
        }
        String apiUrl = "${type}/${id}/variables/${existingVariable.key}"

        String bodyJson = existingVariable.getUpdateVariableJson(updatedVariable)

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update variable with key ${existingVariable.key} in ${type} ${id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Variable newVariable = new Variable(responseJson)
        return newVariable
    }

    /**
     * Updates a project web hook
     * @param project
     * @param ciToolsProject
     * @param pipelineTriggerToken
     * @param existingWebhook
     * @param updatedWebhook
     * @return
     */
    static Webhook updateWebhook(Project project, Project ciToolsProject, PipelineTriggerToken pipelineTriggerToken, Webhook existingWebhook, Webhook updatedWebhook) {

        //First remove variable references in the url so the variables can later be deleted
        String method = 'PUT'
        String apiUrl = "projects/${project.id}/hooks/${existingWebhook.id}"

        String url = Webhook.resolveUrlVariables(existingWebhook.url, ciToolsProject, pipelineTriggerToken)

        String bodyJson = """{
  "url": "${url}"
}"""

        String response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)

        //Delete all old variables
        List<String> variableNames = Webhook.getUrlVariableNames(existingWebhook.url)
        variableNames.forEach(name -> {
            //DELETE /projects/:id/hooks/:hook_id/url_variables/:key
            method = 'DELETE'
            apiUrl = "projects/${project.id}/hooks/${existingWebhook.id}/url_variables/${name}"

            response = CI.executeRequest(Context.instance.ciConfig(),
                                         method,
                                         apiUrl,
                                         Context.instance.env())
            if (null == response) {
                //throw new RuntimeException("Failed to delete project web hook with name ${existingWebhook.name} variable ${name} in project ${project.id}.")
                Output.logWarn("Failed to delete project web hook with name ${existingWebhook.name} variable ${name} in project ${project.id}.")
            }
        })

        //Now update the webhook (the url should not reference variables)
        //PUT /projects/:id/hooks/:hook_id
        method = 'PUT'
        apiUrl = "projects/${project.id}/hooks/${existingWebhook.id}"

        bodyJson = existingWebhook.getUpdateWebhookJson(ciToolsProject, pipelineTriggerToken, updatedWebhook)

        response = CI.executeRequest(Context.instance.ciConfig(),
                                            method,
                                            apiUrl,
                                            Context.instance.env(),
                                            bodyJson)
        if (null == response) {
            throw new RuntimeException("Failed to update project web hook with name ${existingWebhook.name} in project ${project.id}.")
        }
        JsonSlurper slurper = new JsonSlurper()
        Object responseJson = slurper.parseText(response.toString())
        Webhook newWebhook = new Webhook(responseJson)

        //Create new variables
        variableNames = Webhook.getUrlVariableNames(updatedWebhook.url)
        variableNames.forEach(name -> {
            String value = Webhook.getUrlVariableValue(name, ciToolsProject, pipelineTriggerToken)

            //PUT /projects/:id/hooks/:hook_id/url_variables/:key
            method = 'PUT'
            apiUrl = "projects/${project.id}/hooks/${newWebhook.id}/url_variables/${name}"

            bodyJson = """{
  "value": "${value}"
}"""
            response = CI.executeRequest(Context.instance.ciConfig(),
                                         method,
                                         apiUrl,
                                         Context.instance.env(),
                                         bodyJson)
            if ( null == response ) {
                throw new RuntimeException("Failed to re-create project web hook with name ${existingWebhook.name} variable ${name} in project ${project.name}.")
            }
        })

        //Make sure the url with variables is used afterwards
        method = 'PUT'
        apiUrl = "projects/${project.id}/hooks/${newWebhook.id}"

        bodyJson = """{
  "url": "${updatedWebhook.url}"
}"""
        response = CI.executeRequest(Context.instance.ciConfig(),
                                     method,
                                     apiUrl,
                                     Context.instance.env(),
                                     bodyJson)
        if ( null == response ) {
            throw new RuntimeException("Failed to update project web hook with name ${existingWebhook.name} url in project ${project.name}.")
        }
        slurper = new JsonSlurper()
        responseJson = slurper.parseText(response.toString())
        newWebhook = new Webhook(responseJson)

        return newWebhook
    }
}