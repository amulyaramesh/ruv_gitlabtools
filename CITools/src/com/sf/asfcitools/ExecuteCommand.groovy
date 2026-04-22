package com.sf.asfcitools

class ExecuteCommand {

    @SuppressWarnings('unused')
    static boolean isUnix() {
        return ! System.getProperty("os.name").startsWith("Windows")
    }

    /**
     * Executes a shell command on Unix with sh and on Windows with bat
     * @param dir
     * @param args
     * @param env
     * @param logToStdOut default is true
     * @param logToStdErr default is true
     * @return
     * @throws IOException
     */
    static List<Object> execCommand(String dir, List<Object> args, Map<String, String> env, boolean logToStdOut = true, boolean logToStdErr = true)
            throws IOException {
        return exec(dir, args, env, logToStdOut, logToStdErr)
    }

    /**
     * Executes a shell command on Unix with sh and on Windows with bat
     * @param dir
     * @param args
     * @param env
     * @param logToStdOut default is true
     * @param logToStdErr default is true
     * @throws IOException
     */
    static void execCommandFail(String dir, List<Object> args, Map<String, String> env, boolean logToStdOut = true, boolean logToStdErr = true)
        throws IOException {
        int exitCode = execCommandReturnExitCode(dir, args, env, logToStdOut, logToStdErr)
        if ( 0 != exitCode ) {
            throw new RuntimeException('Error running command \'' + args.join(' ') + '\' in \'' + dir + '\': ' + exitCode)
        }
    }

    /**
     * Executes a shell command on Unix with sh and on Windows with bat
     * @param dir
     * @param args
     * @param env
     * @param logToStdOut default is true
     * @param logToStdErr default is true
     * @return the status of the command
     * @throws IOException
     */
    static int execCommandReturnExitCode(String dir, List<Object> args, Map<String, String> env, boolean logToStdOut = true, boolean logToStdErr = true)
        throws IOException {
        List<Object> result = exec(dir, args, env, logToStdOut, logToStdErr)
        int exitCode = (int)result.get(0)
        return exitCode
    }

    /**
     * Executes a shell command on Unix with sh and on Windows with bat
     * @param dir
     * @param args
     * @param env
     * @param logToStdOut default is true
     * @param logToStdErr default is true
     * @return the stdout of the command
     * @throws IOException
     */
    static String execCommandReturnStdout(String dir, List<Object> args, Map<String, String> env, boolean logToStdOut = true, boolean logToStdErr = true)
        throws IOException {
        List<Object> result = exec(dir, args, env, logToStdOut, logToStdErr)
        String stdout = (String)result.get(1)
        return stdout
    }

    /**
     * Executes a shell command on Unix with sh and on Windows with bat
     * @param dir
     * @param args
     * @param env
     * @param logToStdOut default is true
     * @param logToStdErr default is true
     * @return the stderr of the command
     * @throws IOException
     */
    @SuppressWarnings('unused')
    static String execCommandReturnStderr(String dir, List<String> args, Map<String, String> env, boolean logToStdOut = true, boolean logToStdErr = true)
        throws IOException {
        List<Object> result = exec(dir, args, env, logToStdOut, logToStdErr)
        String stderr = (String)result.get(2)
        return stderr
    }

    /**
     * Executes a shell command on Unix with sh and on Windows with bat
     * @param dir
     * @param args
     * @param env
     * @param logToStdOut default is true
     * @param logToStdErr default is true
     * @return a list with<ul>
     * <li>status<li>
     * <li>stdout<li>
     * <li>stderr<li>
     * </ul>
     * @throws IOException
     */
    private static List<Object> exec(String dir, List<Object> args, Map<String, String> env, boolean logToStdOut = true, boolean logToStdErr = true)
        throws IOException {

        List<Object> allArgs = new ArrayList<>(args)

        String[] envp = getEnvs(env)

        if ( logToStdOut ) {
            //System.out.println('Command dir: ' + dir)
            System.out.println('Command: ' + allArgs.join(' '))
            //System.out.println('Command env: ' + envp)
        }

        File workingDir = null;
        if ( (null == dir) || (dir.trim().isEmpty()) || dir.equals('.') ) {
            workingDir = new File('.')
        }
        else {
            workingDir = new File(dir)
        }
        Process p
        int exitCode = -1000
        String stdout
        String stderr

        try {
            p = Runtime.getRuntime().exec(allArgs.toArray(new String[0]), envp, workingDir)

            String encoding = System.getProperty('file.encoding')

            ByteArrayOutputStream stdoutStream = new ByteArrayOutputStream()
            ByteArrayOutputStream stderrStream = new ByteArrayOutputStream()
            Thread stdoutThread = new Thread(new StreamReader(p.getInputStream(), stdoutStream, logToStdOut ? System.out : null))
            Thread stderrThread = new Thread(new StreamReader(p.getErrorStream(), stderrStream, logToStdErr ? System.err : null))

            stdoutThread.start()
            stderrThread.start()

            try {
                exitCode = p.waitFor()
                stdoutThread.join()
                stderrThread.join()
            }
            catch (InterruptedException e) {
                e.printStackTrace()
            }

            stdout = new String(stdoutStream.toByteArray(), encoding)
            stderr = new String(stderrStream.toByteArray(), encoding)

            //System.out.println('Command exit code: ' + exitCode)
            //System.out.println('Command stdout: ' + stdout)
            //System.out.println('Command stderr: ' + stderr)
        }
        catch (Exception e) {
            e.printStackTrace()
            exitCode = -1001
            stdout = null
            stderr = e.toString()
        }

        List<Object> result = new ArrayList<Object>()
        result.add(exitCode)
        result.add(stdout)
        result.add(stderr)

        return result
    }

    private static String[] getEnvs(Map<String, String> env) {
        Map<String, String> env_ = new HashMap<>()
        env_.putAll(System.getenv())
        if ( null != env ) {
            env_.putAll(env)
        }
        List<String> envs = new ArrayList<String>()
        for ( Map.Entry<String, String> entry : env_.entrySet() ) {
            if ( null != entry.getValue() ) {
                envs.add(entry.getKey() + '=' + entry.getValue())
            }
            else {
                Output.logDebug("Ignore environment variable ${entry.getKey()} as its value is null.")
            }
        }
        return envs.toArray(String[])
    }

    private static class StreamReader implements Runnable{
        InputStream input
        OutputStream output
        OutputStream log

        private StreamReader(InputStream input, OutputStream output, OutputStream log) {
            this.input = input
            this.output = output
            this.log = log
        }

        @Override
        void run() {
            try {
                int c
                byte[] buff = new byte[1024]
                while( (c = input.read(buff)) > 0 ) {
                    if ( null != output ) {
                        output.write(buff, 0, c)
                    }
                    if ( null != log ) {
                        log.write(buff, 0, c)
                    }
                }
            }
            catch (IOException e) {
                if ( null != log ) {
                    log.write(e.toString().getBytes())
                }
            }
        }
    }
}
