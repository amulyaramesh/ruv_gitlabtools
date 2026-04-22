package com.sf.asfcitools

import java.text.SimpleDateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class DateUtils {
    private static Map<String, Integer> month = new HashMap<>();
    static {
        month.put('Jan', 1);
        month.put('Feb', 2);
        month.put('Mar', 3);
        month.put('Apr', 4);
        month.put('May', 5);
        month.put('Jun', 6);
        month.put('Jul', 7);
        month.put('Aug', 8);
        month.put('Sep', 9);
        month.put('Oct', 10);
        month.put('Nov', 11);
        month.put('Dec', 12);
    }

    /**
     * Parse a date provided by Apex tests (jUnit format) into a date.
     * @param date
     * @return
     */
    static Date parseApexTestDateString(String date) {
        //'Thu Dec 12 2024 01:55:20 PM'

        //'Thu Dec 12 2024 01:55:20 PM' -> 'Dec 12 2024 01:55:20 PM'
        String date_ = date.substring(4)

        //Convert 12-hour-based time to 24 hours based dime
        //01:55:20 PM -> 13:55:20
        String time12 = date_.substring(12)
        String time24 = LocalTime.parse(time12, DateTimeFormatter.ofPattern("h:mm:ss a")).format(DateTimeFormatter.ofPattern("HH:mm:ss"));

        //Convert month shortcut to month number
        //Dec -> 12
        String monthName = date_.substring(0, 3)
        int monthNumber = month.get(monthName)

        //Create a new date string
        date_ = String.valueOf(monthNumber) + date_.substring(3, 12) + ' ' + time24
        SimpleDateFormat dateFormat = new SimpleDateFormat('MM dd yyyy HH:mm:ss');
        return dateFormat.parse(date_)
    }

    /*
     * Changes correct date strings like 2023-11-01T01:01:01+02:00 or
     * 2023-11-01T01:01:01Z into a format which can parse Groovy
     * (2023-11-01T01:01:01+0200), and returns a date
     * from that.
     * @params dateStr
     * @param dateStringFormat the format of the dateString
     * @return
     */
    static Date fixDateString(String dateStr, String dateStringFormat) {
        String fixedDate = dateStr
        if ( dateStr =~ /:\d{2}$/ ) {
            fixedDate = dateStr.substring(0, dateStr.length() - 3)
            fixedDate += dateStr.substring(dateStr.length() - 2)
        }
        if ( -1 != fixedDate.indexOf('T' )) {
            fixedDate = fixedDate.replace('T', ' ')
        }
        if ( -1 != fixedDate.endsWith('Z' )) {
            fixedDate = fixedDate.replace('Z', '+0000')
        }

        Date dateObject = new SimpleDateFormat(dateStringFormat).parse(fixedDate)
        return dateObject
    }

    /**
     * Formats a date so it can be used by Salesforce.
     * @param dateTime
     * @return
     */
    static String formatDateForSalesforce(Date dateTime) {
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss")
        String formattedDate = formatter.format(dateTime)
        formattedDate = formattedDate.replace(' ', 'T')
        return formattedDate
    }
}
