package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container

/**
 * The token
 */
class Token extends Container {

    String id
    String description
    String token

    Token(String id, String description, String token) {
        this.id = id
        this.description = description
        this.token = token
    }

    Token(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['description'], responseJson['token'])
    }
}