package com.sf.asfcisetup.general

import com.sf.asfcisetup.gitlab.Project
import com.sf.asfcitools.FileTools

class SFHappySoupRepositoryHandler extends SFRepositoryHandler {
    static public sfProjectType = "sfproject-happysoup"

    void cloneASFDXOrgSpecConfigFiles(String expectedProjectName, Map<String, Object> repository, Project newProject, String workingDir, String repositoryDir) {
        //Find the name of the SFDX project.
        String sfProjectName = repository['sfProjectName']

        //Clone the template for org-specific files and finally delete the template
        String sfProjectPath = FileTools.joinPath([repositoryDir, sfProjectName])
        File projectDir = new File(sfProjectPath)
        if ( projectDir.exists() && projectDir.isDirectory() ) {
            String orgSpecTemplatePath = FileTools.joinPath([sfProjectPath, 'asfdx-project-@{Org}.json'])
            File orgSpecTemplate = new File(orgSpecTemplatePath)
            if ( orgSpecTemplate.exists() && orgSpecTemplate.isFile() ) {
                Map<String, Object> orgs = Context.instance.ciConfig()['orgs']
                orgs.each(orgEntry -> {
                    String orgKey = orgEntry.key
                    Map<String, Object> org = orgEntry.value

                    String orgSpecPath = orgSpecTemplatePath.replace('@{Org}', orgKey)
                    FileTools.copyFile(orgSpecTemplatePath, orgSpecPath)
                })

                orgSpecTemplate.delete()
            }
        }
    }
}