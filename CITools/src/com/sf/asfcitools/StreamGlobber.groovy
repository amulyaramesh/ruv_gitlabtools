package com.sf.asfcitools

/**
 * A class to read input and error streams.
 */
@SuppressWarnings('unused')
class StreamGlobber extends Thread {

    public String buffer = ''

    private InputStream is
    private String type

    /**
     * Constructor
     * @param is
     * @param type
     */
    StreamGlobber(InputStream is, String type) {
        this.is = is
        this.type = type
    }

    /**
     * Run gobbler
     */
    void run() {
        try {
            InputStreamReader isr = new InputStreamReader(is)
            BufferedReader br = new BufferedReader(isr)
            String line
            while ( (line = br.readLine()) != null) {
                buffer += line+'\n'
            }
        }
        catch (IOException ioe) {
            ioe.printStackTrace()
        }
    }
}
