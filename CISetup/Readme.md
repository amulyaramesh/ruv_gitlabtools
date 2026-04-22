ASFDXTools

Accenture Salesforce ASFTools automated setup

* [ Disclaimer ](#Disclaimer)
* [ Overview ](#Overview)
* [ Preconditions ](#Preconditions)
* [ Configuration file ](#Configuration_file)
* [ Setting placeholder syntax ](#Setting_placeholder_syntax)
* [ Next steps ](#Next_steps)

<a name="Disclaimer"></a>
# Disclaimer
Copyright (c) 2025, Accenture Technology Solutions GmbH
All rights reserved.
Accenture commercial license.
For full license text, see LICENSE.txt file in the repository.

<a name="Overview"></a>
# Overview
This Salesforce ASFTools automated setup is used to setup a CI/CD solution based on Accenture's ASFTools for a project.
There are three steps to follow:
* An Accenture DevOps engineer creates a setup package using the ``CreateSetupPackage.cmd`` script. During this, several sources, archives as well as templates (text files containing settings to resolve during running the setup) are packed together, ending in one package. In some cases, there are multiple packages: one for happy soup projects and one for projects working with unlocked packages. 7Zip is required to create the packages.
* The package is shared to the project's DevOps engineer.
* The project's DevOps engineer setups the package by 
  * extracting CISetup.zip into a folder
  * changes in RunSetup.cmd in that folder the location of the zip binary.
  * finding a token (e.g. a personal access token) from the user which is used to run GitLab activities
  * set an environment variable ``SET CI_CRED_TOKEN=<TOKEN>``
  * optional: set an environment variable ``SET DEBUG==true`` to get debug information
  * executing ``RunSetup.cmd`` in that folder. Again, 7Zip is required for this, and Java as well as Groovy are downloaded automatically if they are not yet available.

When running the setup, all configuration is added resp. updated when it already exists.

<a name="Preconditions"></a>
# Preconditions
A group must be created before the setup script can be started because group creation via Rest is not possible at least in GitLab SaaS. The group needs to be referenced in ciConfig.json.

If a project exists, its project repository content is not updated.

The branch protection rules do not support deploy keys. Those keys can neither be created nor referenced in branch protection rules. Also, existing rules are not deleted. Only new rules are added.

If a project handles an unlocked package, the package installation key must be updated in the INSTALLATIONKEY variable of that project. The same installation key needs to be added to the groups variable with key SFDC_INSTALLATIONKEYS.

The setup is configured using the branching strategy for traditional projects, which are using the branches main, develop, release/all and hotfix/all, including feature branches. 

The Docker container project's CI/CD inbound list is extended with all Salesforce projects, but older/unused projects are not removed.

Variables in groups are added or updated, but older/unused variables are not deleted.

Connections to Slack, Teams and Chatter are not created/configured.

<a name="Configuration_file"></a>
# Configuration file
There is one configuration file that is used during executing the setup named cisetup.json. The file contains several information:
* ``settings``: This contains a list of setting keys and their values. The settings can be reused in the remaining configuration file, but also when template files are copied, resp. template archives are extracted. Some important settings are:
  * ``CI_Edition``: ``Free`` for a free edition, which means that commercial features either are not supported or are implemented with workarounds (like approvals).
  * ``CI_GroupName``, ``CI_GroupKey``: The name and key of the group in GitLab as parent of all projects. This must already exist. 
  * ``CI_UserName``, ``CI_UserEmail``: The name and email address of the user which is used to execute the setup. The user is also set as value into the CI_CRED_USERNAME group variable.
  * ``CITools_Approvers``: List of names of GitLab users that are able to approve a merge request.
  * ``Orgs_*``, ``OrgUserName_*``: Names of orgs and who will connect to them (credentials are stored in group variables). Please note that a DevHub org needs to have the name ``DevHub``.
  * ``SF_Project_Key``: The name of the SF project.
  * ``SF_Project_Name``: This setting is dynamically set during setup execution. While e.g. extracting content of a repository containing a SF project, this setting provides the name of the project, so it can be used as variable. 
* ``git``: Git credential information
* ``ci``: CI/CD tool credential information
* ``projects``: A list of projects that are used by this ASFTools project.
  * The ``type`` defines a type of the repository to allow execution of specific steps for some repositories. Example is renaming the SF project directory after extracting archives. Valid types are ``asfdxtools``, ``asfdxvsc``, ``asfdxbinaries``, ``docker``, ``pmd``, ``citools``, ``sfproject``, ``sfprojectrelease``, ``sfprojectbackup`` and ``sfprojectartifacts``.
  * ``copyFiles``: After creating or forking a repository, copy a file into the repository.
  * ``copyTemplateFiles``: After creating or forking a repository, copy a template file into the repository. Please note that template files need to be text files.
  * ``defaultBranch``: The default branch for the repository.
  * ``extractArchives``: After creating or forking a repository, extract an archive into the repository.
  * ``extractTemplateArchives``: After creating or forking a repository, extract a template archive into the repository. Please note that template archives need to contain only text files.
  * ``forkFrom``: If this setting is available, it provides an absolute url or relative url to the organization from where to fork a repository rather than creating a new one.
  * ``forkFromBranch``: This is the branch to fork. Keep in mind that at least ADO cannot fork one branch only.
  * ``gitStrategy``: The strategy to clone this repository. Can be ``clone`` or ``fetch``.
  * ``initBranch``: The branch used to provide the content during project initialization. This is often main.
  * ``mergeCommitTemplate``: The text to use as merge commit message default.
  * ``onlyAllowMergeIfPipelineSucceeds``: Set whether merge requests can only be merged with successful pipelines. Can be ``true`` or ``false``.
  * ``pipelineVariablesMinimumOverrideRole``: The minimum role which must a user have to be able to configure or run a job that is using variables. The user that executes this setup must have that role to be able to configure pipeline schedules.
  * ``removeSourceBranchAfterMerge``: Whether to remove source branches after merge. Can be ``true`` or ``false``.
  * ``sfProjectName``: This is the name of the SFDX project inside a SFDX repository. Default is the name of the project. But in case of unlocked packages there are several SFDX projects (including one SFDX happy soup), so the correct name can be specified in this setting.
  * ``squashCommitTemplate``: The text to use as squash commit message default.
  * ``squashOption``: Whether squash is enabled or not. Can be ``never``, ``always``, ``default_on`` or ``default_off``.
* ``branches``: A list of branches that are used by this ASFTools project, assigned to a project.
  * Each branch has its name as key, and the value are the branch details.
  * ``baseBranch``: The name of the base branch of this branch. The base branch should be contained previously in the list of branches.
  * ``default``: Whether the branch is the default branch. Only one branch for a project can be the default. Can be ``true`` or ``false``.
* ``branchProtections``: A list of branch protections that are used by this ASFTools project, assigned to a project.
  * Each branch protection has its branch name as key, and the value are the protection details.
  * ``allowForcePush``: Whether it is allowed to force push. Can be ``true`` or ``false``.
  * ``pushAccessLevels``: A list of access levels (with users) to push to this branch.
    * ``accessLevel``: The access level. Can be ``Developer``, ``Maintainer`` or ``Administrator``
    * ``group``: The name of a group assigned to this access level. The group must already exist and accessible for the user which is executing the setup.
    * ``user``: The name of a user assigned to this access level.
  * ``mergeAccessLevels``: A list of access levels (with users) to merge to this branch. See also before.
* ``approvalSetting``: Approval settings assigned to a project. **Approval settings are not tested as they require a commercial license.**
  * ``allowAuthorApproval``: Allow or prevent authors from self approving merge requests; true means authors can self approve. Can be ``true`` or ``false``.
  * ``allowCommitterApproval``: Allow or prevent committers from self approving merge requests. Can be ``true`` or ``false``.
  * ``allowOverridesToApproverListPerMergeRequest``: Allow or prevent overriding approvers per merge request. Can be ``true`` or ``false``.
  * ``requireReauthenticationToApprove``: Require approver to authenticate before adding the approval.. Can be ``true`` or ``false``.
  * ``retainApprovalsOnPush``: Retain approval count on a new push. Can be ``true`` or ``false``.
* ``approvalRules``: Approval rules assigned to a project. **Approval rules are not tested as they require a commercial license.**
  * Each rule has its branch name as key, and the value are the rule details.
  * ``protectedBranches``: The list of protected branches for this rule. This is typically only one branch.
  * ``approvalsRequired``: Whether approvals are required. Can be ``true`` or ``false``.
  * ``groups``: A list of names of groups that can approve. The group must already exist and accessible for the user which is executing the setup.
  * ``users``: A list of name of users that can approve.
* ``pipelineTriggerTokens``: The pipeline trigger tokens that are required in a project.
  * The configuration key for a project is the token description. This description is required later when the token is referenced. Because this, the token description should be available as ``SF_Project_PipelineTriggerTokenDescription`` setting.
* ``variables``: The variables assigned to a project, or (if the project is null) to the group
  * Key is the variable name, value are the variable details.
  * ``project``: null to assigne the variable to the group, otherwise the name of the project the variable belongs to.
  * ``description``: Description of the variable.
  * ``variable_type``: The type of the variable. Can be ``env_var`` or ``file``.
  * ``value``: The value of the variable. If an empty string is provided, by an existing variable already has a non-empty value, this value is not overwritten to avoid replacing manually provided values like secrete.
  * ``protected``: Whether the variable is protected. Can be ``true`` or ``false``.
  * ``raw``: Whether the variable is treated as a raw string. Default: true. When false, variables in the value are expanded. Can be ``true`` or ``false``.
  * ``masked``: Whether the variable is masked. Can be ``true`` or ``false``.
  * ``masked_and_hidden``: Whether the variable is masked and hidden. Can be ``true`` or ``false``.
* ``webhooks``: The webhooks, assigned to a project.
  * The key is the webhook name, and the value are the webhook details.
  * ``description``: The webhook description. 
  * ``url``: The url for the webhook. The url can use url variables with the names ``CITOOLS_PROJECT_ID``, ``PIPELINE_TRIGGER_TOKEN`` or ``PRIVATE_TOKEN``. These variables are replaced with according dynamically determined values (the id of the citools project, the value of the pipeline trigger token previously created, and the private token, for which the CI_CRED_TOKEN value is re-used). For valid webhook syntax with variables, enclose each variable with { and }.
* ``pipelineSchedules``: The pipeline schedules, assigned to a project.
  * The key is the schedule description, the values are the schedule details.
  * ``cron``: Cron schedule, for example: ``0 1 * * *``.
  * ``timezone``: Time zone supported by ActiveSupport::TimeZone, for example: ``Europe/Berlin``.
  * ``ref``: The branch for this schedule. Should start with ``refs/heads/``.
  * ``active``: Whether the schedule is active. Prefer to create schedules inactive and test them before activating them.
  * ``variables``: A map with variables, while the key is the variable name, and the values are the variable details.
    * ``type``: The type of the variable. Can be ``env_var`` or ``file``.
    * ``value``: The value of the variable.
* ``orgs``: A list of orgs used in the project. This is used right now only to determine correct file names for files with org-specific information.
* For ``extractArchives``, ``extractTemplateArchives``, ``copyFiles`` and ``copyTemplateFiles``, separate multiple files by comma. The order files referenced inside these values is important for cases that the same file is provided multiple times.
  Separate multiple files by comma.

At least the following settings inside the configuration file should be adjusted to project needs:
* CI_BaseUrl, CI_Registry, CI_GroupName, CI_GroupKey, CI_UserName, CI_UserEmail
* Orgs_*, OrgUserName_*
* SF_Project_Key

Also update some more configuration file content:
* variables: 
  * Specify the value for SFDC_INSTALLATIONKEYS (contains a comma-separated list of installations keys for all packages to install)
  * Specify the values from connected apps configured for the orgs: *_CONNECTEDAPPCONSUMERKEY, *_CONNECTEDAPPCONSUMERSECRET, *_CONNECTEDAPPJWTKEYFILE
  * Specify the token of a valid approver that is different from the user who owns the token specified in CI_CRED_TOKEN. That user must be a valid approver configured in approval rules. Background is that merge requests are automatically created e.g. when merging changes backwards by using the user that owns CI_CRED_TOKEN. To automatically approve those auto-created merge requests, another user is needed (because the owner of a merge request is not allowed to approve it typically), and this other user is the owner of CI_AUTO_APPROVER_CRED_TOKEN. 
* approvalRules: Add the names of users that are allowed to approve merge requests in the branches. The users must have according permissions.

*Consider backing up the cisetup.json file to be able to re-used it when updating the project. Latest after the project has been configured, store it into the gitlabtools repository (path CISetup).*

<a name="Setting_placeholder_syntax"></a>
# Setting placeholder syntax
The syntax to reference a setting in template files, template archive content and cisetup.json is ``@{<setting name>}``. Environment variables are checked if there is no setting with that name.

As an example, if there is a setting with name ``CI_ProjectName`` in the cisetup.json file, the setting would be referenced with ``@{CI_ProjectName}``.

When resolving settings, the environment variables are also considered.

The setting name inside the reference can be extended by functions to adjust the value:
* ``toLowerCase``: changes the setting value to lower case.
* ``toUpperCase``: changes the setting value to upper case.
* ``inUrl``: replaces all spaces in the setting by '%20'

<a name="Next_steps"></a>
# Next steps
Find below steps to process after running the setup. Many of them are valid for all projects, but some focus on happy soup projects. See below for steps related to unlocked package projects.
* Create the Docker container image by running the according scheduled pipeline in the dockercontainer project.
* Create connected apps in each org and store the key, secret and private key file into the according group variables for the orgs.
* Optionally: Adjust the backup retrieve filter in each branch of the backup repository to your needs. This can also happen later, which means the default filter is applied, and a typical list of metadata types are backed up.
* Run the backup job for each org and verify that the metadata components exist afterwards in the correct branch of the backup repository.
* Optionally: Adjust the retrieve filter of the SF project in the main branch to your needs. This can also happen later, which means the default filter is applied, and a typical list of metadata types are retrieved.
* Optionally: Adjust the deploy filter of the SF project in the main branch to your needs. This can also happen later, which means the default filter is applied, and a typical list of metadata types are deployed.
* Optionally: Configure which information is org-specific and therefore needs to be made anonymous in asfdx-project.json. Store the values for each org in the asfdx-project-* files. If this is done later, the repository content needs to be made anonymous afterwards.  
* Retrieve all components from Prod org using ASFDXTools. If you are using command line,
  * Create a folder on your local disc, like ``C:/Projects``
  * Clone the repository with the SF project to that folder (results in something like ``C:/Projects/citest``)
  * Open a command line and jump into the folder of this repository that contains the SF project (e.g. ``C:/Projects/citest/CITest``)
  * Retrieve the components using ``sf asfdx:source:retrieve --target-org Prod --output-dir C:/Projects/citest/temp/retrieveProd``.
  * Copy the folder ``C:/Projects/citest/temp/retrieveProd/force-app`` into the repository folder (e.g. ``C:/Projects/citest/CITest``)
  * Commit and push the changes to the main branch.
* Merge the main branch into the develop branch, and repeat these steps for the integration org
* Merge the develop branch into the release/all branch, and repeat these steps for the UAT org
* Merge the main branch into the hotfix branch, and repeat these steps for the Hotfix org
* Test the configured jobs:
  * Analyze 
  * Compare org with branch
  * Test
* Test merge requests
  * Do a test change in the development org
  * Retrieve changes into a feature branch based on develop branch and commit
  * Go through the merge request flow to merge the change into the develop branch
  * Verify that the change appears in the integration org
* Test install release job:
  * Merge the develop branch into the release/all branch 
  * Verify the dependencies inside the release descriptor
  * Configure the release descriptor with the test change
  * Run install release to UAT
  * Verify that the change appears in the UAT org
* Test backward merges:
  * Do a test change in a feature branch based on the release/all branch and commit
  * Go through the merge request flow to merge the change into the release/all branch
  * Verify that the change appears in the UAT org
  * Make sure another merge request has been created to the develop branch. Go through this as well, and verify that the changes are now also in the development org.
* Adjust when to run scheduled pipelines to your needs. 
* At that moment, most important features have been tested. More tests should happen, but development can start.
* Share the binaries project with all developers, so they can install ASFDXTools and the Visual Studio Code extension.
* Train users with ASFDXTools, the Visual Studio Code extension, and the CI/CD process in general, including the branching strategy and best practices.
* Discuss more configuration, like back promotion. 

In addition, the following steps are required for projects that work with unlocked packages:
* Create connected apps in the DevHub and store the key, secret and private key file into the according group variables for the DevHub.
* Create the SF packages after running the setup. Configure the packages in the sfdx-project.json files, including their dependencies.
* Adjusts the user and scratch org definition files in all unlocked package projects to your needs.
* Optionally: Adjust the retrieve filter of all unlocked package projects in the main branch to your needs. Merge the changes into all relevant branches.
* Optionally (for org-dependent unlocked packages): Configure which information is org-specific and therefore needs to be made anonymous in asfdx-project.json. Store the values for each org in the asfdx-project-* files. If this is done later, the repository content needs to be made anonymous afterwards.
* Store the package installation keys into the according group variables.
* Update the dependencies inside the release descriptor
