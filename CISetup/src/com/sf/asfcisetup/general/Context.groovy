package com.sf.asfcisetup.general

/**
 * A singleton that provides several information needed in may
 * methods.
 */
class Context {
    private static Context instance = null;

    /**
     * Create an instance of this singleton.
     * @param env
     * @param jobConfig
     * @param ciConfig
     * @return
     */
    static createInstance(Map<String, String> env, Map<String, String> jobConfig, Object ciConfig) {
        instance = new Context(env, jobConfig, ciConfig)
    }

    /**
     * Get the singleton.
     * @return
     */
    static Context getInstance() {
        return instance;
    }

    private Map<String, String> env = null
    private Map<String, String> jobConfig = null
    private Object ciConfig = null

    /**
     * Constructor.
     * Please use createInstance as the constructor is private.
     * @param env
     * @param jobConfig
     * @param ciConfig
     */
    private Context(Map<String, String> env, Map<String, String> jobConfig, Object ciConfig) {
        this.env = env
        this.jobConfig = jobConfig
        this.ciConfig = ciConfig
    }

    /**
     * Get the environment of the setup.
     * @return
     */
    Map<String, String> env() {
        return env
    }

    /**
     * Get the setup job config.
     * @return
     */
    Map<String, String> jobConfig() {
        return jobConfig
    }

    /**
     * Get the setup CI/CD configuration.
     * @return
     */
    Object ciConfig() {
        return ciConfig
    }

    /**
     * If merge request approvals are supported by this GitLab version (which is false for free editions).
     * @return
     */
    boolean supportsMergeRequestApprovals() {
        String edition = this.ciConfig()['settings']['CI_Edition']
        if ( (null != edition) && ('free' != edition.toLowerCase()) ) {
            return true
        }
        return false
    }
}