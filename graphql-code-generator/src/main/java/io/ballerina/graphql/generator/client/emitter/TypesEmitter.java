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

import io.ballerina.graphql.generator.client.model.ClientModel;
import io.ballerina.graphql.generator.client.model.OperationModel;
import io.ballerina.graphql.generator.client.model.ResponseFieldModel;
import io.ballerina.graphql.generator.client.model.ResponseTypeModel;
import io.ballerina.graphql.generator.common.emitter.DocEmitter;
import io.ballerina.graphql.generator.common.emitter.EnumEmitter;
import io.ballerina.graphql.generator.common.emitter.TemplateLoader;
import io.ballerina.graphql.generator.common.emitter.TypeEmitter;
import io.ballerina.graphql.generator.common.model.FieldModel;
import io.ballerina.graphql.generator.common.model.InputTypeModel;
import io.ballerina.graphql.generator.common.model.TypeModel;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Writes the {@code types.bal} file of a client: the connection config types, then the input types, enums and the
 * response type of each operation. A response type includes {@code graphql:GenericResponseWithErrors}, so the
 * {@code query} and {@code mutate} functions of the {@code graphql:Client} bind the whole response to it.
 */
public final class TypesEmitter {

    private static final String CONNECTION_CONFIG_TEMPLATE = "templates/client/connection_config.bal";
    private static final String RECORD_TEMPLATE = "templates/common/record.bal";
    private static final String DOCS = "docs";
    private static final String NAME = "name";
    private static final String FIELDS = "fields";
    private static final String NOT_DEPRECATED = null;
    private static final String FIELD_FORMAT = "%s %s;";
    private static final String OPTIONAL_FIELD_FORMAT = "%s %s?;";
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
                        Stream.of(TemplateLoader.fill(CONNECTION_CONFIG_TEMPLATE, Map.of())),
                        model.inputTypes().stream().map(TypesEmitter::inputType),
                        model.enums().stream().map(EnumEmitter::emit),
                        model.operations().stream().map(OperationModel::responseType)
                                .map(TypesEmitter::responseType))
                .flatMap(stream -> stream)
                .collect(Collectors.joining(BLANK_LINE)) + NEW_LINE;
    }

    private static String inputType(InputTypeModel inputType) {
        return TemplateLoader.fill(RECORD_TEMPLATE, Map.of(
                DOCS, DocEmitter.emit(inputType.description(), NOT_DEPRECATED),
                NAME, inputType.name(),
                FIELDS, inputType.fields().stream()
                        .map(TypesEmitter::inputField)
                        .collect(Collectors.joining(NEW_LINE))));
    }

    // A field that can be left out is optional, so it is only sent when it is set, and the server applies its own
    // default value
    private static String inputField(FieldModel field) {
        boolean optional = field.type().nullable() || field.defaultValue() != null;
        return DocEmitter.emit(field.description(), field.deprecationReason()) + String.format(
                optional ? OPTIONAL_FIELD_FORMAT : FIELD_FORMAT, TypeEmitter.emitAnnotated(field.type()),
                field.name());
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
        return String.format(field.optional() ? OPTIONAL_FIELD_FORMAT : FIELD_FORMAT,
                TypeEmitter.emit(fieldType(field.type(), field.selection())), field.name());
    }

    private static TypeModel fieldType(TypeModel type, ResponseTypeModel selection) {
        if (type.kind() == TypeModel.Kind.LIST) {
            return TypeModel.list(fieldType(type.ofType(), selection), type.nullable());
        }
        return TypeModel.named(selection == null ? type.name() : record(selection), type.nullable(), NOT_ID);
    }
}
