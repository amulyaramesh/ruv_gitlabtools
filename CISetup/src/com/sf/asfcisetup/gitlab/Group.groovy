package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container

/**
 * A group
 */
class Group extends Container {
    String id
    String name
    String description

    Group(String id, String name, String description) {
        this.id = id
        this.name = name
        this.description = description
    }

    Group(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['name'], responseJson['description'])
        this.setAttribute('path', responseJson['path'])
    }
}