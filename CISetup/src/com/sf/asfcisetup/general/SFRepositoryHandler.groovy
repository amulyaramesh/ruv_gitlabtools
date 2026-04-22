package com.sf.asfcisetup.general

import com.sf.asfcisetup.gitlab.Project
import com.sf.asfcitools.FileTools

abstract class SFRepositoryHandler {
    static public sfProjectTemplateName = "sfproject"

    void renameSFProject(String expectedProjectName, Map<String, Object> repository, Project newProject, String workingDir, String repositoryDir) {
        //Find the name of the SFDX project.
        String sfProjectName = repository['sfProjectName']

        //Rename the sfproject directory which comes from
        //the template to the name of the project
        String sfTemplatePath = FileTools.joinPath([repositoryDir, sfProjectTemplateName])
        String sfProjectPath = FileTools.joinPath([repositoryDir, sfProjectName])
        File projectDir = new File(sfTemplatePath)
        if ( projectDir.exists() && projectDir.isDirectory() ) {
            projectDir.renameTo(sfProjectPath)
        }
    }

    void cloneASFDXOrgSpecConfigFiles(String expectedProjectName, Map<String, Object> repository, Project newProject, String workingDir, String repositoryDir) {}

    void createForceApp(String expectedProjectName, Map<String, Object> repository, Project newProject, String workingDir, String repositoryDir) {
        //Find the name of the SFDX project.
        String sfProjectName = repository['sfProjectName']

        String sfProjectPath = FileTools.joinPath([repositoryDir, sfProjectName])
        File projectDir = new File(sfProjectPath)
        if ( projectDir.exists() && projectDir.isDirectory() ) {
            String forceAppPath = FileTools.joinPath([sfProjectPath, 'force-app'])
            File forceApp = new File(forceAppPath)
            if ( !forceApp.exists()) {
                forceApp.mkdirs()
            }
        }
    }

    void createBranches(String expectedProjectName, Map<String, Object> repository, Project newProject, String workingDir, String repositoryDir) {}
}