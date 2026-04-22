package com.sf.asfcitools

import groovy.json.JsonSlurper

class SfdxProject {
    /**
     * Get list of projects inside a repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @return list of projects
     */
    @SuppressWarnings('unused')
    static Object getProjects(ciConfig, jobConfig, Map<String, String> env) {
    
        def projects = null

        String fileName = FileTools.joinPath([env.ABSSOURCEDIR, 'projects.json'])
        File file = new File(fileName)
        if ( file.exists() && file.isFile() ) {
            JsonSlurper slurper = new JsonSlurper()
            def json = slurper.parse(file)
            projects = []
            json.projects.each { project ->
                projects.add(project)
            }
        }
        else {
            throw new RuntimeException('Missing projects.json containing list of projects to build')
        }
        return projects
    }
    
    /**
     * Checks whether a project is a main or demo SFDX project
     * @param projects
     * @param project
     * @return true or false
     */ 
    @SuppressWarnings('unused')
    static boolean projectIsSFDXProject(projects, project) {
        boolean isSFDXProject = false
        projects.each { project_ -> 
            String name = project_.get('name').trim()
            if ( name.contains(project) ) {
                String type_ = project_.get('type').trim()
                if ( 'main' == type_ || 'demo' == type_ ) {
                    isSFDXProject = true
                }
            }
        }
        return isSFDXProject
    }
    
    /**
     * Determines that project inside one repository which matches to the type
     * @param projects
     * @param type
     * @return
     */
    static String getProjectOfType(projects, String type) {
        String typedProject = null
        projects.each { project_ ->
            String name = project_.get('name').trim()
            String type_ = project_.get('type').trim()
            if ( type_.equalsIgnoreCase(type)) {
                typedProject = name
            }
        }
        return typedProject
    }
    
    /**
     * Determines the main SFDX project inside one repository
     * @param projects
     * @return
     */
    static String getMainProject(projects) {
        return getProjectOfType(projects, 'main')
    }
    
    /**
     * Determines the demo SFDX project inside one repository
     * @param projects
     * @return
     */
    static String getDemoProject(projects) {
        return getProjectOfType(projects, 'demo')
    }
    
    /**
     * Determines the regressiontest project inside one repository
     * @param projects
     * @return
     */
    static String getRegressionTestProject(projects) {
        return getProjectOfType(projects, 'regressiontest')
    }
    
    /**
     * Determines the Vlocity project inside one repository
     * @param projects
     * @return
     */
    static String getVlocityProject(projects) {
        return getProjectOfType(projects, 'vlocity')
    }
    
    /**
     * Determines whether a project inside a repository is of a specific type
     * @param projects
     * @param project
     * @param type
     * @return
     */
    static boolean isProjectOfType(projects, String project, String type) {
        boolean isOfType = false
        projects.each { project_ -> 
            String name = project_.get('name').trim()
            String type_ = project_.get('type').trim()
            if ( name.equalsIgnoreCase(project)) {
                if ( type_.equalsIgnoreCase(type)) {
                    isOfType = true
                }
            }
        }
        return isOfType
    }
    
    /**
     * Determines whether a project inside a repository is a main project
     * @param projects
     * @param project
     * @return
     */
    @SuppressWarnings('unused')
    static boolean isMainProject(projects, String project) {
        return isProjectOfType(projects, project, 'main')
    }
    
    /**
     * Determines whether a project inside a repository is a demo project
     * @param projects
     * @param project
     * @return
     */
    @SuppressWarnings('unused')
    static boolean isDemoProject(projects, String project) {
        return isProjectOfType(projects, project, 'demo')
    }
    
    /**
     * Determines whether a project inside a repository is a lightningtestingservice project
     * @param projects
     * @param project
     * @return
     */
    @SuppressWarnings('unused')
    static boolean isLTSTestProject(projects, String project) {
        return isProjectOfType(projects, project, 'lightningtestingservice')
    }
    
    /**
     * Determines whether a project inside a repository is a regressiontest project
     * @param projects
     * @param project
     * @return
     */
    @SuppressWarnings('unused')
    static boolean isRegressionTestProject(projects, String project) {
        return isProjectOfType(projects, project, 'regressiontest')
    }
    
    /**
     * Determines whether a project inside a repository is a Vlocity project
     * @param projects
     * @param project
     * @return
     */
    @SuppressWarnings('unused')
    static boolean isVlocityProject(projects, String project) {
        return isProjectOfType(projects, project, 'vlocity')
    }

    /**
     * Get list of projects inside a repository
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param mainProject
     * @return list of projects
     */
    @SuppressWarnings('unused')
    static Object getSfdxProjectDescriptor(ciConfig, jobConfig, Map<String, String> env, String mainProject) {

        String fileName = FileTools.joinPath([env.ABSSOURCEDIR, mainProject, 'sfdx-project.json'])
        //System.out.println('SFDX Project Descriptor name: ' + fileName)
        File file = new File(fileName)
        if ( file.exists() && file.isFile() ) {
            JsonSlurper slurper = new JsonSlurper()
            Object json = slurper.parse(file)
            return json
        }
        throw new RuntimeException('Missing sfdx-project.json for main project ' + mainProject)
    }
}
