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
import io.ballerina.graphql.generator.client.model.ResponseFieldModel;
import io.ballerina.graphql.generator.client.model.ResponseTypeModel;
import io.ballerina.graphql.generator.common.emitter.EnumEmitter;
import io.ballerina.graphql.generator.common.emitter.RecordEmitter;
import io.ballerina.graphql.generator.common.emitter.TemplateLoader;
import io.ballerina.graphql.generator.common.emitter.TypeEmitter;
import io.ballerina.graphql.generator.common.mapper.TypeMapper;
import io.ballerina.graphql.generator.common.model.TypeModel;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Writes the {@code types.bal} file of a client: the connection config types, then the API keys config, input
 * types, enums and the response type of each operation. A response type includes
 * {@code graphql:GenericResponseWithErrors}, so the {@code query} and {@code mutate} functions of the
 * {@code graphql:Client} bind the whole response to it.
 */
public final class TypesEmitter {

    private static final String CONNECTION_CONFIG_TEMPLATE = "templates/client/connection_config.bal";
    private static final String API_KEYS_CONFIG_TEMPLATE = "templates/client/api_keys_config.bal";
    private static final String AUTH = "auth";
    private static final String FIELDS = "fields";
    private static final String NO_AUTH = "";
    private static final String BASIC_AUTH_FIELD = "graphql:CredentialsConfig";
    private static final String BEARER_AUTH_FIELD = "graphql:BearerTokenConfig";
    private static final String AUTH_FIELD_FORMAT = "    # Configurations related to client authentication%n"
            + "    %s auth;%n";
    private static final String API_KEY_FIELD_FORMAT = "# The value of the `%s` header%n"
            + "@display {label: \"\", kind: \"password\"}%nstring %s;";
    private static final String FIELD_FORMAT = "%s %s;";
    private static final String INLINE_RECORD_FORMAT = "record {|%n%s%n|}";
    private static final String RESPONSE_TYPE_FORMAT = "public type %s record {|%n"
            + "*graphql:GenericResponseWithErrors;%n"
            + "%s data;%n"
            + "|};";
    private static final boolean NOT_ID = false;
    private static final String NEW_LINE = System.lineSeparator();
    private static final String BLANK_LINE = NEW_LINE + NEW_LINE;

    private TypesEmitter() {
    }

    /**
     * Writes the types file for a client.
     *
     * @param model the client model
     * @return the file content
     */
    public static String emit(ClientModel model) {
        return Stream.of(
                        Stream.of(connectionConfig(model.auth())),
                        apiKeysConfig(model.auth().apiKeyHeaders()),
                        model.inputTypes().stream().map(inputType ->
                                RecordEmitter.emit(inputType.name(), inputType.fields(), inputType.description())),
                        model.enums().stream().map(EnumEmitter::emit),
                        model.operations().stream().map(OperationModel::responseType)
                                .map(TypesEmitter::responseType))
                .flatMap(stream -> stream)
                .collect(Collectors.joining(BLANK_LINE)) + NEW_LINE;
    }

    private static String connectionConfig(AuthConfigModel auth) {
        String authField = switch (auth.kind()) {
            case NONE -> NO_AUTH;
            case BASIC -> String.format(AUTH_FIELD_FORMAT, BASIC_AUTH_FIELD);
            case BEARER -> String.format(AUTH_FIELD_FORMAT, BEARER_AUTH_FIELD);
        };
        return TemplateLoader.fill(CONNECTION_CONFIG_TEMPLATE, Map.of(AUTH, authField));
    }

    private static Stream<String> apiKeysConfig(List<String> headers) {
        if (headers.isEmpty()) {
            return Stream.empty();
        }
        String fields = headers.stream()
                .map(header -> String.format(API_KEY_FIELD_FORMAT, header, TypeMapper.escapeName(header)))
                .collect(Collectors.joining(NEW_LINE));
        return Stream.of(TemplateLoader.fill(API_KEYS_CONFIG_TEMPLATE, Map.of(FIELDS, fields)));
    }

    private static String responseType(ResponseTypeModel responseType) {
        return String.format(RESPONSE_TYPE_FORMAT, responseType.name(), record(responseType));
    }

    private static String record(ResponseTypeModel responseType) {
        return String.format(INLINE_RECORD_FORMAT, responseType.fields().stream()
                .map(TypesEmitter::field)
                .collect(Collectors.joining(NEW_LINE)));
    }

    private static String field(ResponseFieldModel field) {
        return String.format(FIELD_FORMAT, TypeEmitter.emit(fieldType(field.type(), field.selection())),
                field.name());
    }

    private static TypeModel fieldType(TypeModel type, ResponseTypeModel selection) {
        if (type.kind() == TypeModel.Kind.LIST) {
            return TypeModel.list(fieldType(type.ofType(), selection), type.nullable());
        }
        return TypeModel.named(selection == null ? type.name() : record(selection), type.nullable(), NOT_ID);
    }
}
