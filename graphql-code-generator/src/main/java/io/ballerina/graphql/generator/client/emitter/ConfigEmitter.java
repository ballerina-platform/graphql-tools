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

package io.ballerina.graphql.generator.client.emitter;

import io.ballerina.graphql.generator.client.model.AuthConfigModel;
import io.ballerina.graphql.generator.client.model.ClientModel;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Writes the {@code config.bal} file of a client: the configurable values the client is created with, which are
 * read from {@code Config.toml}. Secrets have no default value, so they are never written into the generated code.
 */
public final class ConfigEmitter {

    private static final String SERVICE_URL_FORMAT = """
            # The URL of the GraphQL service
            configurable string serviceUrl = %s;""";
    private static final String BASIC_AUTH = """
            # The username for basic authentication
            configurable string username = ?;

            # The password for basic authentication
            configurable string password = ?;""";
    private static final String BEARER_AUTH = """
            # The token for bearer token authentication
            configurable string token = ?;""";
    private static final String API_KEYS = """
            # The API keys sent as headers with each request
            configurable ApiKeysConfig apiKeysConfig = ?;""";
    private static final String REQUIRED_VALUE = "?";
    private static final String STRING_LITERAL_FORMAT = "\"%s\"";
    private static final String BACKSLASH = "\\";
    private static final String ESCAPED_BACKSLASH = "\\\\";
    private static final String QUOTE = "\"";
    private static final String ESCAPED_QUOTE = "\\\"";
    private static final String NEW_LINE = System.lineSeparator();
    private static final String BLANK_LINE = NEW_LINE + NEW_LINE;

    private ConfigEmitter() {
    }

    /**
     * Writes the config file for a client.
     *
     * @param model the client model
     * @return the file content
     */
    public static String emit(ClientModel model) {
        List<String> configurables = new ArrayList<>();
        configurables.add(String.format(SERVICE_URL_FORMAT, serviceUrl(model.endpoint().url())));
        AuthConfigModel auth = model.auth();
        switch (auth.kind()) {
            case BASIC -> configurables.add(BASIC_AUTH);
            case BEARER -> configurables.add(BEARER_AUTH);
            case NONE -> {
            }
        }
        if (!auth.apiKeyHeaders().isEmpty()) {
            configurables.add(API_KEYS);
        }
        return configurables.stream()
                .map(configurable -> configurable.lines().collect(Collectors.joining(NEW_LINE)))
                .collect(Collectors.joining(BLANK_LINE)) + NEW_LINE;
    }

    private static String serviceUrl(String url) {
        if (url == null) {
            return REQUIRED_VALUE;
        }
        return String.format(STRING_LITERAL_FORMAT,
                url.replace(BACKSLASH, ESCAPED_BACKSLASH).replace(QUOTE, ESCAPED_QUOTE));
    }
}
