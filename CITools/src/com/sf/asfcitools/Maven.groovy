package com.sf.asfcitools

class Maven {

    /**
     * Runs regression tests
     * @param ciConfig
     * @param jobConfig
     * @param env
     * @param org
     * @param project
     */
    static void runRegressionTests(ciConfig, jobConfig, Map<String, String> env, String baseDir, String org, String project) {
        String instanceUrl = ciConfig['orgs'][org]['instanceurl']
        String apiVersion = ciConfig['orgs'][org]['apiversion']
        String userName = ciConfig['orgs'][org]['username']

        //noinspection GroovyConstantIfStatement
        if ( true ) {
            String dir = FileTools.joinPath([baseDir, project, 'library'])
            String[] command = [jobConfig['MAVEN_COMMAND'],
                                '-Dorg.slf4j.simpleLogger.log.org.apache.maven.cli.transfer.Slf4jMavenTransferListener=warn',
                                '--batch-mode',
                                'clean',
                                'compile',
                                'install']
            int rc = ExecuteCommand.execCommandReturnExitCode(dir, Arrays.asList(command), env)
            if (rc != 0) {
                throw new RuntimeException('SFDX compile regression test library failed: ' + rc)
            }
        }
        //noinspection GroovyConstantIfStatement
        if ( true ) {
            String dir = FileTools.joinPath([baseDir, project, 'regressiontests'])
            String driverType = ciConfig['selenium']['drivertype']
            String headless = 'true'
            String platform = ciConfig['selenium']['platform']
            String remoteNodeUrl = ciConfig['selenium']['remotenodeurl']
            String suiteXmlFiles = ciConfig['selenium']['suitexmlfiles']
            String outputDirectory = FileTools.joinPath([baseDir, 'temp', 'regressiontests'])

            String consumerKeyCredId = ciConfig['orgs'][org]['connectedappconsumerkeycredid']
            String consumerSecretCredId = ciConfig['orgs'][org]['connectedappconsumersecretcredid']
            String passwordSecTokenCredId = ciConfig['orgs'][org]['passwordsectokencredid']

            String consumerKey = env.get(consumerKeyCredId)
            String consumerSecret = env.get(consumerSecretCredId)
            String passwordSecToken= env.get(passwordSecTokenCredId)

            System.out.println('Execute regression tests defined in ' + suiteXmlFiles + ' in org ' + org + ' as ' + userName + ' with ' + driverType + ' driver assuming platform ' + platform + ' with headless=' + headless)
            String[] command = [jobConfig['MAVEN_COMMAND'],
                                '-Djava.util.logging.config.file=../logging.properties',
                                '-Dsurefire.suiteXmlFiles=' + suiteXmlFiles,
                                '-Dsf.serverurl=' + instanceUrl,
                                '-Dsf.apiversion=' + apiVersion,
                                '-Dselenium.drivertype=' + driverType]
            List<String> commandList = new ArrayList<String>(Arrays.asList(command))
            if ( ( null != ciConfig['selenium']['driverversion'] ) && ( ! ciConfig['selenium']['driverversion'].trim().isEmpty() ) ) {
                commandList.add('-Dselenium.driverversion=' + ciConfig['selenium']['driverversion'])
            }
            commandList.add('-Dselenium.platform=' + platform)
            commandList.add('-Dselenium.headless=' + headless)
            commandList.add('-Dselenium.remotenodeurl=' + remoteNodeUrl)
            commandList.add('-Dselenium.outputdirectory=' + outputDirectory)
            commandList.add('-Dsf.username=' + userName)
            commandList.add('-Dsf.password=' + passwordSecToken)
            commandList.add('-Dsf.consumerkey=' + consumerKey)
            commandList.add('-Dsf.consumersecret=' + consumerSecret)
            if ( ( null != env.proxyHost && ( ! env.proxyHost.isEmpty() ) ) ||
                 ( null != env.proxyPort && ( ! env.proxyPort.isEmpty() ) ) ) {
                commandList.add('-DproxySet=true')
            }
            if ( ( null != env.proxyHost && ( ! env.proxyHost.isEmpty() ))) {
                commandList.add('-DproxyHost=' + env.proxyHost)
            }
            if ( ( null != env.proxyPort && ( ! env.proxyPort.isEmpty() ))) {
                commandList.add('-DproxyPort=' + env.proxyPort)
            }
            if ( ( null != env.proxyUser && ( ! env.proxyUser.isEmpty() ))) {
                commandList.add('-DproxyUser=' + env.proxyUser)
            }
            if ( ( null != env.proxyPassword && ( ! env.proxyPassword.isEmpty() ))) {
                commandList.add('-DproxyPassword=' + env.proxyPassword)
            }
            commandList.add('--batch-mode')
            commandList.add('clean')
            commandList.add('test')
            int rc = ExecuteCommand.execCommandReturnExitCode(dir, commandList, env)
            if ( 0 != rc ) {
                throw new RuntimeException('SFDX running regression test failed: ' + rc)
            }
        }
    }
}
