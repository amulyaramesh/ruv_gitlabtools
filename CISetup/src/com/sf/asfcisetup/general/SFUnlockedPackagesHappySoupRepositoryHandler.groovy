package com.sf.asfcisetup.general

import com.sf.asfcisetup.gitlab.Project

class SFUnlockedPackagesHappySoupRepositoryHandler extends SFUnlockedPackagesRepositoryHandler {
    static public sfProjectType = "sfproject-unlockedpackage-happysoup"

    void cloneASFDXOrgSpecConfigFiles(String expectedProjectName, Map<String, Object> repository, Project newProject, String workingDir, String repositoryDir) {
        new SFHappySoupRepositoryHandler().cloneASFDXOrgSpecConfigFiles(expectedProjectName, repository, newProject, workingDir, repositoryDir)
    }
}