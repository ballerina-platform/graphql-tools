/*
 * Copyright (c) 2026 WSO2 LLC. (http://www.wso2.com).
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.graphql.generator.common.mapper;

import graphql.schema.GraphQLList;
import graphql.schema.GraphQLNamedType;
import graphql.schema.GraphQLNonNull;
import graphql.schema.GraphQLScalarType;
import graphql.schema.GraphQLType;
import graphql.schema.GraphQLTypeUtil;
import io.ballerina.compiler.syntax.tree.SyntaxInfo;
import io.ballerina.compiler.syntax.tree.SyntaxKind;
import io.ballerina.graphql.generator.common.model.TypeModel;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Maps GraphQL types to Ballerina types.
 */
public final class TypeMapper {

    private static final boolean NULLABLE = true;
    private static final boolean NON_NULL = false;
    private static final boolean IS_ID = true;
    private static final String NO_CUSTOM_SCALAR_TYPE = null;
    // A leading digit, or any character that is not a letter, digit or underscore.
    private static final Pattern INVALID_IDENTIFIER_CHARACTER = Pattern.compile("^\\p{Nd}|[^\\p{L}\\p{Nd}_]");
    private static final int FIRST_CHARACTER = 0;
    private static final String UNICODE_ESCAPE_FORMAT = "\\u{%X}";
    private static final String ERROR_UNSUPPORTED_SCALAR = "Custom scalar \"%s\" is not supported.";
    private static final String ERROR_INVALID_NAME = "\"%s\" cannot be used as a Ballerina identifier.";

    private TypeMapper() {
    }

    /**
     * Maps a GraphQL type to a Ballerina type, e.g. {@code [Book!]} to {@code Book[]?}.
     *
     * @param type the GraphQL type
     * @return the Ballerina type
     * @throws IllegalArgumentException if the type is a custom scalar
     */
    public static TypeModel map(GraphQLType type) {
        return map(type, Scalar.ID.getBallerinaType());
    }

    /**
     * Maps a GraphQL type to a Ballerina type, using the given Ballerina type for the GraphQL {@code ID} scalar,
     * e.g. {@code [ID!]} to {@code int[]?} when the ID type is {@code int}.
     *
     * @param type   the GraphQL type
     * @param idType the Ballerina type of the {@code ID} scalar, e.g. {@code int}
     * @return the Ballerina type
     * @throws IllegalArgumentException if the type is a custom scalar
     */
    public static TypeModel map(GraphQLType type, String idType) {
        return map(type, NULLABLE, idType, NO_CUSTOM_SCALAR_TYPE);
    }

    /**
     * Maps a GraphQL type to a Ballerina type, using the given Ballerina types for the GraphQL {@code ID} scalar and
     * for every custom scalar, e.g. {@code DateTime!} to {@code anydata} when the custom scalar type is
     * {@code anydata}.
     *
     * @param type             the GraphQL type
     * @param idType           the Ballerina type of the {@code ID} scalar, e.g. {@code string}
     * @param customScalarType the Ballerina type of every custom scalar, e.g. {@code anydata}
     * @return the Ballerina type
     */
    public static TypeModel map(GraphQLType type, String idType, String customScalarType) {
        return map(type, NULLABLE, idType, customScalarType);
    }

    /**
     * Checks whether a GraphQL type is the {@code ID} scalar, or a list of it, e.g. {@code ID!} or {@code [ID!]}.
     *
     * @param type the GraphQL type
     * @return whether the type is the {@code ID} scalar, ignoring lists and non-null wrappers
     */
    public static boolean isId(GraphQLType type) {
        return GraphQLTypeUtil.unwrapAll(type) instanceof GraphQLScalarType scalarType
                && Scalar.fromGraphqlName(scalarType.getName()).filter(Scalar.ID::equals).isPresent();
    }

    /**
     * Makes a name a valid Ballerina identifier. A keyword is quoted, e.g. {@code type} becomes {@code 'type}, and a
     * character that cannot appear in an identifier is escaped, e.g. {@code my-schema} becomes {@code my\-schema}.
     *
     * @param name a GraphQL or schema file name
     * @return the name as a valid Ballerina identifier
     * @throws IllegalArgumentException if the name cannot be made a valid identifier
     */
    public static String escapeName(String name) {
        if (SyntaxInfo.isKeyword(name)) {
            return SyntaxKind.SINGLE_QUOTE_TOKEN.stringValue() + name;
        }
        if (SyntaxInfo.isIdentifier(name)) {
            return name;
        }
        String escaped = INVALID_IDENTIFIER_CHARACTER.matcher(name)
                .replaceAll(match -> Matcher.quoteReplacement(escapeCharacter(match.group())));
        if (!SyntaxInfo.isIdentifier(escaped)) {
            throw new IllegalArgumentException(String.format(ERROR_INVALID_NAME, name));
        }
        return escaped;
    }

    private static String escapeCharacter(String character) {
        int codePoint = character.codePointAt(FIRST_CHARACTER);
        return Character.isWhitespace(codePoint) ? String.format(UNICODE_ESCAPE_FORMAT, codePoint)
                : SyntaxKind.BACK_SLASH_TOKEN.stringValue() + character;
    }

    private static TypeModel map(GraphQLType type, boolean nullable, String idType, String customScalarType) {
        if (type instanceof GraphQLNonNull nonNull) {
            return map(nonNull.getWrappedType(), NON_NULL, idType, customScalarType);
        }
        if (type instanceof GraphQLList list) {
            return TypeModel.list(map(list.getWrappedType(), NULLABLE, idType, customScalarType), nullable);
        }
        GraphQLNamedType namedType = (GraphQLNamedType) type;
        if (isId(namedType)) {
            return TypeModel.named(idType, nullable, IS_ID);
        }
        return TypeModel.named(ballerinaName(namedType, customScalarType), nullable);
    }

    private static String ballerinaName(GraphQLNamedType type, String customScalarType) {
        if (type instanceof GraphQLScalarType) {
            return Scalar.fromGraphqlName(type.getName())
                    .map(Scalar::getBallerinaType)
                    .or(() -> Optional.ofNullable(customScalarType))
                    .orElseThrow(() -> new IllegalArgumentException(
                            String.format(ERROR_UNSUPPORTED_SCALAR, type.getName())));
        }
        return escapeName(type.getName());
    }
}
