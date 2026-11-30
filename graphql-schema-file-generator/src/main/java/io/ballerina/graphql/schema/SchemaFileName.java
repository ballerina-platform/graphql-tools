/*
 *  Copyright (c) 2026, WSO2 LLC. (http://www.wso2.com) All Rights Reserved.
 *
 *  WSO2 LLC. licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied.  See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */

package io.ballerina.graphql.schema;

import org.apache.commons.io.FilenameUtils;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Names the SDL schema file written for a GraphQL service.
 */
public final class SchemaFileName {

    private static final String PREFIX = "schema_";
    private static final String EXTENSION = ".graphql";
    private static final String PATH_SEPARATOR = "/";
    private static final String WORD_SEPARATOR = "_";
    private static final String NON_ALPHANUMERIC = "[^a-zA-Z0-9]";

    private SchemaFileName() {
    }

    /**
     * Builds the schema file name of a service from its base path and listener, so the name doesn't depend on
     * the order of the services.
     *
     * @param balFilePath  the path of the Ballerina file that holds the service
     * @param basePath     the base path of the service, empty for the root path and for a service object
     * @param listenerName the port or listener name of the service, empty if there is none
     * @return the schema file name
     */
    public static String of(String balFilePath, String basePath, String listenerName) {
        if (basePath.isBlank()) {
            return PREFIX + normalize(FilenameUtils.removeExtension(balFilePath)) + EXTENSION;
        }
        String path = basePath.startsWith(PATH_SEPARATOR) ? basePath.substring(1) : basePath;
        String name = path.replaceAll(PATH_SEPARATOR, WORD_SEPARATOR);
        if (!listenerName.isBlank()) {
            name = name + WORD_SEPARATOR + listenerName;
        }
        return PREFIX + normalize(name) + EXTENSION;
    }

    private static String normalize(String name) {
        String[] words = name.split(NON_ALPHANUMERIC);
        if (words.length > 0) {
            return Arrays.stream(words)
                    .filter(word -> !word.isBlank())
                    .collect(Collectors.joining(WORD_SEPARATOR));
        }
        return name;
    }
}
