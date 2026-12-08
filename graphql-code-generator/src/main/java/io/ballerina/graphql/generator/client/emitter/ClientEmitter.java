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
import io.ballerina.graphql.generator.client.model.OperationModel;
import io.ballerina.graphql.generator.client.model.ParameterModel;
import io.ballerina.graphql.generator.common.emitter.TemplateLoader;
import io.ballerina.graphql.generator.common.emitter.TypeEmitter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Writes the {@code client.bal} file: a client class with a remote function for each operation. Each function
 * sends its GraphQL document with the {@code query} or {@code mutate} function of the {@code graphql:Client} and
 * binds the response to the operation's response type.
 */
public final class ClientEmitter {

    private static final String TEMPLATE = "templates/client/client_file.bal";
    private static final String FUNCTION_TEMPLATE = "templates/client/remote_function.bal";
    private static final String NAME = "name";
    private static final String API_KEYS_FIELD = "apiKeysField";
    private static final String INIT_PARAMETERS = "initParameters";
    private static final String API_KEYS_INIT = "apiKeysInit";
    private static final String FUNCTIONS = "functions";
    private static final String PARAMETERS = "parameters";
    private static final String RESPONSE_TYPE = "responseType";
    private static final String DOCUMENT = "document";
    private static final String METHOD = "method";
    private static final String ARGUMENTS = "arguments";
    private static final String SERVICE_URL_PARAMETER = "string serviceUrl";
    private static final String CONFIG_PARAMETER = "ConnectionConfig config";
    private static final String OPTIONAL_CONFIG_PARAMETER = "ConnectionConfig config = {}";
    private static final String API_KEYS_PARAMETER = "ApiKeysConfig apiKeysConfig";
    private static final String API_KEYS_FIELD_DECLARATION = "final readonly & ApiKeysConfig apiKeysConfig;";
    private static final String API_KEYS_ASSIGNMENT = "self.apiKeysConfig = apiKeysConfig.cloneReadOnly();";
    private static final String API_KEYS_HEADERS = "headers = self.apiKeysConfig";
    private static final String QUERY_METHOD = "query";
    private static final String MUTATE_METHOD = "mutate";
    private static final String DOCUMENT_ARGUMENT = "document";
    private static final String PARAMETER_FORMAT = "%s %s";
    private static final String OPTIONAL_PARAMETER_FORMAT = "%s %s = ()";
    private static final String VARIABLE_FORMAT = "\"%s\": %s";
    private static final String VARIABLES_FORMAT = "{%s}";
    private static final String LIST_SEPARATOR = ", ";
    // A backtick ends a template string and "${" starts an interpolation, so both are written as interpolations
    private static final Pattern TEMPLATE_SPECIAL_TEXT = Pattern.compile("`|\\$\\{");
    private static final String ESCAPED_TEMPLATE_TEXT_FORMAT = "${\"%s\"}";
    private static final String NEW_LINE = System.lineSeparator();
    private static final String BLANK_LINE = NEW_LINE + NEW_LINE;

    private ClientEmitter() {
    }

    /**
     * Writes the client file.
     *
     * @param model the client model
     * @return the file content
     */
    public static String emit(ClientModel model) {
        boolean hasApiKeys = !model.auth().apiKeyHeaders().isEmpty();
        return TemplateLoader.fill(TEMPLATE, Map.of(
                NAME, model.clientName(),
                API_KEYS_FIELD, hasApiKeys ? NEW_LINE + API_KEYS_FIELD_DECLARATION : "",
                INIT_PARAMETERS, String.join(LIST_SEPARATOR, initParameters(model.auth())),
                API_KEYS_INIT, hasApiKeys ? NEW_LINE + API_KEYS_ASSIGNMENT : "",
                FUNCTIONS, model.operations().stream()
                        .map(operation -> BLANK_LINE + remoteFunction(operation, hasApiKeys))
                        .collect(Collectors.joining()))) + NEW_LINE;
    }

    // The connection config is required when it holds the auth config, and optional parameters come last
    private static List<String> initParameters(AuthConfigModel auth) {
        boolean hasAuth = auth.kind() != AuthConfigModel.Kind.NONE;
        boolean hasApiKeys = !auth.apiKeyHeaders().isEmpty();
        List<String> parameters = new ArrayList<>();
        parameters.add(SERVICE_URL_PARAMETER);
        if (hasAuth) {
            parameters.add(CONFIG_PARAMETER);
        }
        if (hasApiKeys) {
            parameters.add(API_KEYS_PARAMETER);
        }
        if (!hasAuth) {
            parameters.add(OPTIONAL_CONFIG_PARAMETER);
        }
        return parameters;
    }

    private static String remoteFunction(OperationModel operation, boolean hasApiKeys) {
        return TemplateLoader.fill(FUNCTION_TEMPLATE, Map.of(
                NAME, operation.name(),
                PARAMETERS, operation.parameters().stream()
                        .map(ClientEmitter::parameter)
                        .collect(Collectors.joining(LIST_SEPARATOR)),
                RESPONSE_TYPE, operation.responseType().name(),
                DOCUMENT, escapeTemplateText(operation.document()),
                METHOD, operation.kind() == OperationModel.Kind.MUTATION ? MUTATE_METHOD : QUERY_METHOD,
                ARGUMENTS, String.join(LIST_SEPARATOR, arguments(operation.parameters(), hasApiKeys))));
    }

    private static String parameter(ParameterModel parameter) {
        String format = parameter.type().nullable() ? OPTIONAL_PARAMETER_FORMAT : PARAMETER_FORMAT;
        return String.format(format, TypeEmitter.emit(parameter.type()), parameter.name());
    }

    private static List<String> arguments(List<ParameterModel> parameters, boolean hasApiKeys) {
        List<String> arguments = new ArrayList<>();
        arguments.add(DOCUMENT_ARGUMENT);
        if (!parameters.isEmpty()) {
            arguments.add(String.format(VARIABLES_FORMAT, parameters.stream()
                    .map(parameter -> String.format(VARIABLE_FORMAT, parameter.variableName(), parameter.name()))
                    .collect(Collectors.joining(LIST_SEPARATOR))));
        }
        if (hasApiKeys) {
            arguments.add(API_KEYS_HEADERS);
        }
        return arguments;
    }

    private static String escapeTemplateText(String text) {
        return TEMPLATE_SPECIAL_TEXT.matcher(text).replaceAll(match ->
                Matcher.quoteReplacement(String.format(ESCAPED_TEMPLATE_TEXT_FORMAT, match.group())));
    }
}
