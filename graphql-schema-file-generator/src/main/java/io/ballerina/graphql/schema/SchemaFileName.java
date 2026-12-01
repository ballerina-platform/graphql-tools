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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Names the SDL schema file written for a GraphQL service.
 */
public final class SchemaFileName {

    private static final String PREFIX = "schema_";
    private static final String EXTENSION = ".graphql";
    private static final String PATH_SEPARATOR = "/";
    private static final String WORD_SEPARATOR = "_";
    // A letter or digit of any language is kept, so a base path such as /café or /книги stays in the name.
    private static final String NON_ALPHANUMERIC = "[^\\p{L}\\p{N}]";

    private SchemaFileName() {
    }

    /**
     * Builds the schema file name of a service from its base path and listener, or from the variable name of a
     * service object, so the name doesn't depend on the order of the services.
     *
     * @param balFilePath the path of the Ballerina file that holds the service
     * @param basePath    the base path of the service, empty for the root path and for a service object
     * @param name        the port or listener name of the service, or the variable name of a service object, empty
     *                    if there is none
     * @return the schema file name
     */
    public static String of(String balFilePath, String basePath, String name) {
        List<String> parts = new ArrayList<>();
        String path = basePath.startsWith(PATH_SEPARATOR) ? basePath.substring(1) : basePath;
        if (!path.isBlank()) {
            parts.add(path.replaceAll(PATH_SEPARATOR, WORD_SEPARATOR));
        }
        if (!name.isBlank()) {
            parts.add(name);
        }
        // Only a service with neither, such as a root service on a port with no name, is named after its file.
        String fileName = parts.isEmpty() ? FilenameUtils.removeExtension(balFilePath)
                : String.join(WORD_SEPARATOR, parts);
        return PREFIX + normalize(fileName) + EXTENSION;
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
