package com.sf.asfcisetup.general

import com.sf.asfcisetup.gitlab.Branch
import com.sf.asfcisetup.gitlab.CISetup
import com.sf.asfcisetup.gitlab.Project

class SFBackupRepositoryHandler extends SFRepositoryHandler {
    static public sfProjectType = "sfprojectbackup"

    void createBranches(String expectedProjectName, Map<String, Object> repository, Project project, String workingDir, String repositoryDir) {
        String initBranch = repository['initBranch']
        List<Branch> existingBranches = CISetup.getProjectBranches(project)

        Map<String, Object> orgs = Context.instance.ciConfig()['orgs']
        orgs.each(orgEntry -> {
            String orgKey = orgEntry.key
            Map<String, Object> org = orgEntry.value

            String backupBranchName = orgKey.toLowerCase()

            Map<String, Object> expectedBranch = new HashMap<>()
            expectedBranch.put('baseBranch', initBranch)
            expectedBranch.put('default', false)

            CISetup.ensureProjectBranchExist(project, backupBranchName, expectedBranch, existingBranches)
        })
    }
}