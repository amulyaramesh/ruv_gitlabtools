package com.sf.asfcitools

import java.text.SimpleDateFormat
import java.util.regex.Pattern

class Output {

    /**
     * Prefixes resp. postfixes a text with control characters for color formatting
     * command line output.
     * @param text
     * @param controlCharacters
     * @return
     */
    public static String chalk(String text, List<AnsiControlCharacter> controlCharacters) {
        String chalkedText = ''
        for ( controlCharacter in controlCharacters ) {
            chalkedText += controlCharacter.getValue()
        }
        chalkedText += text
        chalkedText += AnsiControlCharacter.Normal.getValue()
        return chalkedText
    }

    /**
     * Adds an debug message to the output log.
     * Please note that SF CLI commands provide debug output by
     * configuring something like "set DEBUG=*".
     * @param message
     */
    public static void logDebug(String message) {
        def systemEnv = System.getenv()
        String debug = systemEnv.get('DEBUG')
        if ( (null != debug) && (!'false'.equalsIgnoreCase(debug)) ) {
            String chalkedMessage = Output.chalk(message, [AnsiControlCharacter.Black, AnsiControlCharacter.Italic])
            System.out.println(chalkedMessage)
        }
    }

    /**
     * Adds an error message to the output log
     * @param message
     */
    public static void logError(String message) {
        String chalkedMessage = Output.chalk(message, [AnsiControlCharacter.Red, AnsiControlCharacter.Bold])
        System.out.println(chalkedMessage)
    }

    /**
     * Adds a level 1 section to the output log
     * @param message
     */
    public static void logLevel1Section(String message) {
        Output.newSection(message, "=")
    }

    /**
     * Adds a level 2 section to the output log
     * @param message
     */
    public static void logLevel2Section(String message) {
        Output.newSection(message, "-")
    }

    /**
     * Adds a level 3 section to the output log
     * @param message
     */
    public static void logLevel3Section(String message) {
        Output.newSection(message, ".")
    }

    /**
     * Adds an normal message to the output log
     * @param message
     */
    public static void logNormal(String message) {
        String chalkedMessage = Output.chalk(message, [AnsiControlCharacter.Black, AnsiControlCharacter.Bold])
        System.out.println(chalkedMessage)
    }

    /**
     * Adds a success message to the output log
     * @param message
     */
    public static void logSuccess(String message) {
        String chalkedMessage = Output.chalk(message, [AnsiControlCharacter.Green, AnsiControlCharacter.Bold])
        System.out.println(chalkedMessage)
    }

    /**
     * Adds a title to the output log
     * @param message
     */
    public static void logTitle(String message) {
        Output.newSection(message, "#")
    }

    /**
     * Adds a success message to the output log
     * @param message
     */
    public static void logWarn(String message) {
        String chalkedMessage = Output.chalk(message, [AnsiControlCharacter.Brown, AnsiControlCharacter.Bold])
        System.out.println(chalkedMessage)
    }

    /**
     * Adds a section to the output log
     * @param message
     * @param controlCharacters
     */
    private static void newSection(String message, String character) {
        Date currentTime = new Date()
        String currentTimeStr = currentTime.format('HH:mm:ss', TimeZone.getTimeZone('UTC'))

        System.out.println('')
        String prePostLine = Output.chalk(character.repeat(message.length()), [AnsiControlCharacter.Blue, AnsiControlCharacter.Bold])
        System.out.println(prePostLine)
        String chalkedMessage = Output.chalk(message, [AnsiControlCharacter.Blue, AnsiControlCharacter.Bold])
        System.out.println("${chalkedMessage} (${currentTimeStr})")
        System.out.println(prePostLine)
    }

    /**
     * Remove special characters from text.
     * @param line
     * @param replaceTableCharacters whether to replace table characters or not, default is not
     * @return
     */
    public static String unChalk(String line, boolean replaceTableCharacters = false) {
        Pattern pattern = Pattern.compile(/\x1b\[3\dm/)
        String unChalkedLine = line.replace('[1m', '').replace('[22m', '').replaceAll(pattern, '');
        if ( true == replaceTableCharacters ) {
            unChalkedLine = unChalkedLine.replace('|', '').replace('│', '').replace(/\u2502/, '')
        }
        return unChalkedLine;
    }
}

