package com.sf.asfcitools

import groovy.json.JsonSlurper
import org.apache.tools.ant.util.regexp.Regexp

class Release {
    /**
     * Get the release descriptor
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @return
     */
    static Object getReleaseDescriptor(ciConfig, jobConfig, Map<String, String> env, String baseDir) {
        String rdName = FileTools.joinPath([baseDir, 'release.json'])
        File rdFile = new File(rdName)
        if ( !rdFile.exists() ) {
            throw new RuntimeException('Could not find release descriptor ' + rdName)
        }
        JsonSlurper slurper = new JsonSlurper()
        Object rdObj = slurper.parse(rdFile)
        return rdObj
    }

    /**
     * Get dependencies for an org from the release descriptor
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param rdObj
     * @param org
     * @return list of dependencies, or null if there is no dependency for this org
     */
    static List<Object> getDependenciesForOrg(ciConfig, jobConfig, Map<String, String> env, Object rdObj, String org) {
        if ( null != rdObj ) {
            Object dependencies = rdObj.get('dependencies')
            if ( null != dependencies ) {
                if (dependencies instanceof List) {
                    //Old-style dependencies, where there are no dependencies per org
                    return (List<Object>) dependencies
                }
                else {
                    //New style dependencies, where there are dependencies for each org
                    Object orgDescriptor = dependencies.get(org)
                    if (null != orgDescriptor) {
                        if (orgDescriptor instanceof List) {
                            return (List<Object>) orgDescriptor
                        }
                    }
                }
            }
        }

        return null
    }

    /**
     * Creates a summary from all passed dependencies
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param baseDir
     * @param dependencies
     * @return a summary for all dependencies (a map with the dependency name as key and a map with more information as value)
     */
    static void addDependencySummaryToJobConfig(ciConfig, jobConfig, Map<String, String> env, String baseDir, List<Object> dependencies) {
        Map<String, String> prefixToKeys = new LinkedHashMap<>();
        prefixToKeys.put('package', 'name');
        prefixToKeys.put('packageId', 'name');
        prefixToKeys.put('project', 'name');
        prefixToKeys.put('label', 'label');
        prefixToKeys.put('versionNumber', 'versionNumber');
        prefixToKeys.put('tag', 'tag');
        prefixToKeys.put('versionRange', 'versionRange');
        prefixToKeys.put('description', 'description');

        Map<String, Map<String, String>> deps = new LinkedHashMap()
        for ( def dependency in dependencies ) {
            String name = null
            Map<String, String> dep = new LinkedHashMap<>()
            for ( def key in prefixToKeys.keySet()) {
                if (null != dependency.get(key)) {
                    String value = dependency.get(key)
                    if ( 'package' == key ) {
                        name = value
                    }
                    else
                    if ( 'packageId' == key ) {
                        name = value
                    }
                    else
                    if ( 'description' == key ) {
                        name = value
                    }
                    else
                    if ( 'project' == key ) {
                        //Also add the repository Url
                        String repPath = Release.getRepositoryPathFromProjectName(ciConfig, value)
                        name = "${value} (${repPath})"
                    }
                    else {
                        String entry = prefixToKeys.get(key)
                        if ('tag' == key) {
                            //Add also the commit Id for the tag
                            String projectName = dependency.get('project')
                            String repPath = Release.getRepositoryPathFromProjectName(ciConfig, projectName)
                            String repName = repPath.substring(repPath.lastIndexOf('/') + 1)
                            String containerId = CI.getContainerId(ciConfig, jobConfig, env, repName)
                            String commitId = CI.getCommitIdForRef(ciConfig, jobConfig, env, containerId, value, 'tags')
                            if (value != commitId) {
                                value = "${value} (${commitId})"
                            }
                        }
                        else
                        if ('versionRange' == key) {
                            //Add also the commit Ids for the version range
                            String projectName = dependency.get('project')
                            String repPath = Release.getRepositoryPathFromProjectName(ciConfig, projectName)
                            String repName = repPath.substring(repPath.lastIndexOf('/') + 1)
                            String containerId = CI.getContainerId(ciConfig, jobConfig, env, repName)
                            value = CI.addCommitsToVersionRange(ciConfig, jobConfig, env, baseDir, containerId, value)
                        }
                        dep.put(entry, value)
                    }
                }
            }
            deps.put(name, dep)
        }

        jobConfig['DEPENDENCIES'] = deps
    }

    /**
     * Returns the repository path created from a project name.
     * The path is build by using release/srcurlpatterns from the ciconfig.json
     * together with the project name.
     * @param ciConfig
     * @param projectName
     * @return
     */
    static private String getRepositoryPathFromProjectName(ciConfig, String projectName) {
        String repUrlPattern = ciConfig['repkeys']['release']['srcurlpatterns']
        String repPath = null
        if ( repUrlPattern.contains('%PROJECTNAME_LOWER%')) {
            repPath = repUrlPattern.replace('%PROJECTNAME_LOWER%', projectName.toLowerCase())
        }
        else
        if ( repUrlPattern.contains('%PROJECTNAME%')) {
            repPath = repUrlPattern.replace('%PROJECTNAME%', projectName)
        }

        return repPath
    }
}
