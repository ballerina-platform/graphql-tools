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

package io.ballerina.graphql.generator.common.mapper;

import graphql.language.ArrayValue;
import graphql.language.BooleanValue;
import graphql.language.EnumValue;
import graphql.language.FloatValue;
import graphql.language.IntValue;
import graphql.language.NullValue;
import graphql.language.ObjectValue;
import graphql.language.StringValue;
import graphql.schema.GraphQLEnumType;
import graphql.schema.GraphQLEnumValueDefinition;
import graphql.schema.GraphQLInputObjectField;
import graphql.schema.GraphQLInputObjectType;
import io.ballerina.graphql.generator.common.model.EnumModel;
import io.ballerina.graphql.generator.common.model.EnumValueModel;
import io.ballerina.graphql.generator.common.model.FieldModel;
import io.ballerina.graphql.generator.common.model.InputTypeModel;
import io.ballerina.graphql.generator.common.model.TypeModel;

import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Maps the GraphQL input types, enums and default values that service and client generation share.
 */
public final class DefinitionMapper {

    private static final String NIL_LITERAL = "()";
    private static final String STRING_LITERAL_FORMAT = "\"%s\"";
    private static final String MAPPING_FIELD_FORMAT = "%s: %s";
    private static final String VALUE_SEPARATOR = ", ";
    private static final String LIST_START = "[";
    private static final String LIST_END = "]";
    private static final String MAPPING_START = "{";
    private static final String MAPPING_END = "}";
    private static final String ERROR_UNSUPPORTED_DEFAULT_VALUE = "Default value \"%s\" is not supported.";

    private DefinitionMapper() {
    }

    /**
     * Maps a GraphQL input type to a record.
     *
     * @param inputType the GraphQL input type
     * @param fieldType gives the Ballerina type of each field
     * @return the input type model
     */
    public static InputTypeModel inputType(GraphQLInputObjectType inputType,
                                           Function<GraphQLInputObjectField, TypeModel> fieldType) {
        return new InputTypeModel(TypeMapper.escapeName(inputType.getName()),
                inputType.getFields().stream().map(field -> inputField(field, fieldType.apply(field))).toList(),
                inputType.getDescription());
    }

    /**
     * Maps a GraphQL enum.
     *
     * @param enumType the GraphQL enum
     * @return the enum model
     */
    public static EnumModel enumType(GraphQLEnumType enumType) {
        return enumType(enumType, DefinitionMapper::enumValue);
    }

    /**
     * Maps a GraphQL enum, mapping each value with the given function.
     *
     * @param enumType  the GraphQL enum
     * @param enumValue maps each enum value
     * @return the enum model
     */
    public static EnumModel enumType(GraphQLEnumType enumType,
                                     Function<GraphQLEnumValueDefinition, EnumValueModel> enumValue) {
        return new EnumModel(TypeMapper.escapeName(enumType.getName()),
                enumType.getValues().stream().map(enumValue).toList(), enumType.getDescription());
    }

    /**
     * Maps a GraphQL enum value.
     *
     * @param value the GraphQL enum value
     * @return the enum value model
     */
    public static EnumValueModel enumValue(GraphQLEnumValueDefinition value) {
        return new EnumValueModel(TypeMapper.escapeName(value.getName()), value.getDescription(),
                value.isDeprecated() ? value.getDeprecationReason() : null);
    }

    /**
     * Returns a GraphQL default value as a Ballerina literal, e.g. {@code ()} for {@code null}.
     *
     * @param value the GraphQL value
     * @return the Ballerina literal
     */
    public static String literal(Object value) {
        if (value instanceof IntValue intValue) {
            return intValue.getValue().toString();
        }
        if (value instanceof FloatValue floatValue) {
            return floatValue.getValue().toString();
        }
        if (value instanceof StringValue stringValue) {
            return String.format(STRING_LITERAL_FORMAT, stringValue.getValue());
        }
        if (value instanceof BooleanValue booleanValue) {
            return String.valueOf(booleanValue.isValue());
        }
        if (value instanceof EnumValue enumValue) {
            return TypeMapper.escapeName(enumValue.getName());
        }
        if (value instanceof NullValue) {
            return NIL_LITERAL;
        }
        if (value instanceof ArrayValue arrayValue) {
            return arrayValue.getValues().stream()
                    .map(DefinitionMapper::literal)
                    .collect(Collectors.joining(VALUE_SEPARATOR, LIST_START, LIST_END));
        }
        if (value instanceof ObjectValue objectValue) {
            return objectValue.getObjectFields().stream()
                    .map(field -> String.format(MAPPING_FIELD_FORMAT, TypeMapper.escapeName(field.getName()),
                            literal(field.getValue())))
                    .collect(Collectors.joining(VALUE_SEPARATOR, MAPPING_START, MAPPING_END));
        }
        throw new IllegalArgumentException(String.format(ERROR_UNSUPPORTED_DEFAULT_VALUE, value));
    }

    private static FieldModel inputField(GraphQLInputObjectField field, TypeModel type) {
        return new FieldModel(TypeMapper.escapeName(field.getName()), type,
                field.hasSetDefaultValue() ? literal(field.getInputFieldDefaultValue().getValue()) : null,
                field.getDescription(), field.isDeprecated() ? field.getDeprecationReason() : null);
    }
}
