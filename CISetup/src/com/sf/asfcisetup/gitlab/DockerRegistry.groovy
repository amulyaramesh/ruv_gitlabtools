package com.sf.asfcisetup.gitlab

import com.sf.asfcisetup.general.Container

/**
 * The Docker registry
 */
class DockerRegistry extends Container {
    String id
    String name

    DockerRegistry(String id, String name) {
        this.id = id
        this.name = name
    }

    DockerRegistry(Object responseJson) {
        this(responseJson['id'].toString(), responseJson['name'])
        this.setAttribute('path', responseJson['path'])
        this.setAttribute('project_id', responseJson['project_id'])
        this.setAttribute('location', responseJson['location'])
        this.setAttribute('status', responseJson['status'])
    }
}