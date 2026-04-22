package com.sf.asfcitools

/**
 * Control characters to format command line output
 */
public enum AnsiControlCharacter{
    Black ("\u001B[37m"),
    Blue("\u001B[34m"),
    Bold ("\u001B[1m"),
    Brown ("\u001B[33m"),
    Green ("\u001B[32m"),
    Italic ("\u001B[3m"),
    Normal ("\u001B[0m"),
    Red ("\u001B[31m")

    final String value

    AnsiControlCharacter(String value) {
        this.value = value
    }

    String getValue() {
        return this.value
    }

    String toString(){
        value
    }

    String getKey() {
        name()
    }
}
