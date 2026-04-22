package com.sf.asfcitools

class SonarQube {

    /**
     * Execute static code analyzis for Apex using SonarQube
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param repKey
     * @param buildNumber
     * @param fromBranch
     * @param fromHash
     * @param toBranch
     * @param prID
     * @param baseDir
     */
    static void runStaticCodeAnalyzis4ApexSonar(ciConfig, jobConfig, Map<String, String> env, String repKey, String buildNumber, String fromBranch, String fromHash, String toBranch, String prID, String baseDir) {
        String passwordId = ciConfig['sonarqube']['cred_id']
        String password = env.get(passwordId)
        String[] command = [jobConfig['SONAR_COMMAND'],
                            '-Dsonar.organization=' + ciConfig['sonarqube']['organization'],
                            '-Dsonar.host.url=' + ciConfig['sonarqube']['host_url'],
                            '-Dsonar.login=' + ciConfig['sonarqube']['username'],
                            '-Dsonar.password=' + password
                            ]

        List<String> commandList = new ArrayList<String>(Arrays.asList(command))
        if (null != prID) {
            commandList.add('-Dsonar.projectVersion=' + prID + '-' + buildNumber)
            commandList.add('-Dsonar.projectKey=' + ciConfig['repkeys'][repKey]['branches'][toBranch]['sonarqube']['projectkey'])
            commandList.add('-Dsonar.projectName=' + ciConfig['repkeys'][repKey]['branches'][toBranch]['sonarqube']['projectkey'])
            commandList.add('-Dsonar.pullrequest.key=' + prID)
            commandList.add('-Dsonar.pullrequest.branch=' + fromBranch)
            commandList.add('-Dsonar.pullrequest.base=' + toBranch)
            commandList.add('-Dsonar.pullrequest.bitbucketcloud.triggerCommit=' + fromHash)
        }
        else {
            commandList.add('-Dsonar.projectVersion=' + buildNumber)
            commandList.add('-Dsonar.projectKey=' + ciConfig['repkeys'][repKey]['branches'][fromBranch]['sonarqube']['projectkey'])
            commandList.add('-Dsonar.projectName=' + ciConfig['repkeys'][repKey]['branches'][fromBranch]['sonarqube']['projectkey'])
            commandList.add('-Dsonar.branch.name=' + fromBranch)
        }
        commandList.add('-Dsonar.sources=.')
        commandList.add('-Dsonar.inclusions=**/*.cls,**/*.trigger,**/*.js,**/*.page,**/*.component')
        commandList.add('-Dsonar.exclusions=**/*Test.cls')
        commandList.add('-Dsonar.sourceEncoding=UTF-8')

        int rc = ExecuteCommand.execCommandReturnExitCode(baseDir, commandList, env)
        if (rc != 0) {
            throw new RuntimeException('Sonar scan failed: ' + rc)
        }
    }
}