package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container

/**
 * A user
 */
class User extends Container {
    String id
    String userName
    String state
    boolean locked
    String email

    User(String id, String userName, String state, boolean locked, String email) {
        this.id = id
        this.userName = userName
        this.state = state
        this.locked = locked
        this.email = email
    }

    User(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['username'], responseJson['state'], responseJson['locked'], responseJson['public_email'])
    }
}