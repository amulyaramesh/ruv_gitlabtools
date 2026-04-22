package com.sf.asfcisetup.general
/**
 * A base class for any information container.
 * The base class provides attributes to extensions.
 */
class Container {
    Map<String, Object> attributes

    Container() {
    }

    Object getAttribute(String key) {
        if ( null == this.attributes ) {
            return null
        }
        return this.attributes.get(key)
    }

    void setAttribute(String key, Object value) {
        if ( null == this.attributes ) {
            this.attributes = new HashMap<>()
        }
        this.attributes.put(key, value)
    }

    /*boolean equals(Map<String, Object> expectedAttributes) {
        if ( this.attributes.size() != expectedAttributes.size() ) {
            return false
        }

        expectedAttributes.keySet().forEach(expectedAttributeKey -> {
            if ( this.getAttribute(expectedAttributeKey) != expectedAttributes.get(expectedAttributeKey)) {
                return false
            }
        })

        return true
    }*/

    boolean compareAttribute(String key, Object value) {
        if ( this.getAttribute(key) != value ) {
            return false
        }
        return true
    }

    String getUpdatedAttributeJson(String key, Object value, String json, boolean asString = true) {
        String json_ = ''
        if ( this.getAttribute(key) != value ) {
            if ( ! json.isEmpty() ) {
                json_ += ",\n"
            }
            if ( asString ) {
                json_ += "  \"${key}\": \"${value}\""
            }
            else {
                json_ += "  \"${key}\": ${value}"
            }
        }
        return json_
    }
}