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

package io.ballerina.graphql.generator.client.mapper;

import graphql.language.AstPrinter;
import graphql.language.DirectivesContainer;
import graphql.language.Document;
import graphql.language.Field;
import graphql.language.FragmentDefinition;
import graphql.language.FragmentSpread;
import graphql.language.InlineFragment;
import graphql.language.ListType;
import graphql.language.NonNullType;
import graphql.language.OperationDefinition;
import graphql.language.Selection;
import graphql.language.SelectionSet;
import graphql.language.Type;
import graphql.language.TypeName;
import graphql.language.VariableDefinition;
import graphql.schema.GraphQLEnumType;
import graphql.schema.GraphQLFieldDefinition;
import graphql.schema.GraphQLFieldsContainer;
import graphql.schema.GraphQLInputObjectType;
import graphql.schema.GraphQLList;
import graphql.schema.GraphQLNamedType;
import graphql.schema.GraphQLNonNull;
import graphql.schema.GraphQLObjectType;
import graphql.schema.GraphQLSchema;
import graphql.schema.GraphQLType;
import graphql.schema.GraphQLTypeUtil;
import io.ballerina.graphql.generator.client.exception.ClientGenerationException;
import io.ballerina.graphql.generator.client.model.ClientModel;
import io.ballerina.graphql.generator.client.model.OperationModel;
import io.ballerina.graphql.generator.client.model.ParameterModel;
import io.ballerina.graphql.generator.client.model.ResponseFieldModel;
import io.ballerina.graphql.generator.client.model.ResponseTypeModel;
import io.ballerina.graphql.generator.common.mapper.DefinitionMapper;
import io.ballerina.graphql.generator.common.mapper.Scalar;
import io.ballerina.graphql.generator.common.mapper.TypeMapper;
import io.ballerina.graphql.generator.common.model.EnumModel;
import io.ballerina.graphql.generator.common.model.InputTypeModel;
import io.ballerina.graphql.generator.common.model.TypeModel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Builds the client model from a GraphQL schema and the query documents run against it.
 */
public final class ClientModelMapper {

    private static final String CUSTOM_SCALAR_TYPE = "anydata";
    private static final String TYPENAME_FIELD = "__typename";
    private static final TypeModel TYPENAME_TYPE = TypeModel.named(Scalar.STRING.getBallerinaType(), false);
    private static final String RESPONSE_SUFFIX = "Response";
    private static final String DOCUMENT_SEPARATOR = System.lineSeparator();
    private static final ResponseTypeModel NO_SELECTION = null;
    private static final String NO_NAME = null;
    private static final boolean ALWAYS_SELECTED = false;
    private static final String NO_DEFAULT_VALUE = null;
    private static final Set<String> CONDITIONAL_DIRECTIVES = Set.of("include", "skip");
    private static final String INIT_FUNCTION = "init";
    private static final String ERROR_UNNAMED_OPERATION =
            "Every operation needs a name, as the name is used for its client function.";
    private static final String ERROR_INIT_OPERATION = "Operation \"init\" can't be a client function, as the client "
            + "already has an init function. Rename the operation.";
    private static final String ERROR_DUPLICATE_OPERATION = "Operation \"%s\" is defined more than once.";
    // The client function keeps the operation's document in a local of this name
    private static final Set<String> FUNCTION_LOCALS = Set.of("document");
    private static final String ERROR_RESERVED_VARIABLE = "Variable \"$%s\" of operation \"%s\" can't be used, as "
            + "the client function already uses the name \"%s\". Rename the variable.";
    // The types the connection_config.bal template writes to types.bal
    private static final Set<String> CLIENT_TYPES = Set.of("ConnectionConfig", "ClientHttp1Settings", "KeepAlive",
            "Chunking", "ProxyConfig");
    private static final String ERROR_CLIENT_TYPE_CLASH =
            "Schema type \"%s\" can't be used, as the client already has a type of that name.";
    private static final String ERROR_RESPONSE_TYPE_CLASH = "Operation \"%s\" can't be a client function, as its "
            + "response type \"%s\" is also the name of %s. Rename the operation.";
    private static final String OPERATION_OWNER = "operation \"%s\"";
    private static final String INPUT_TYPE_OWNER = "input type \"%s\"";
    private static final String ENUM_OWNER = "enum \"%s\"";
    private static final String ERROR_SUBSCRIPTION = "Subscription \"%s\" is not supported yet.";
    private static final String ERROR_NO_ROOT_TYPE = "Operation \"%s\" is a %s, but the schema has no %s type.";
    private static final String ERROR_UNKNOWN_TYPE = "Type \"%s\" is not defined in the schema.";
    private static final String ERROR_UNKNOWN_FIELD = "Field \"%s\" is not defined on type \"%s\".";
    private static final String ERROR_UNKNOWN_FRAGMENT = "Fragment \"%s\" is not defined.";
    private static final String ERROR_POLYMORPHIC_SELECTION =
            "Selecting fields of \"%s\" inside \"%s\" is not supported yet.";

    private final GraphQLSchema schema;

    public ClientModelMapper(GraphQLSchema schema) {
        this.schema = schema;
    }

    /**
     * Builds the client model.
     * <p>
     * Each named query or mutation becomes a remote function. Its parameters are its variables, the required ones
     * first. A variable's default value becomes the parameter default, and a nullable variable without one
     * defaults to {@code ()}, which is sent as {@code null}. Its response is bound to a record named
     * after it, e.g. {@code country} gives {@code CountryResponse}. The fields of named fragments are added to the
     * records that spread them.
     *
     * @param clientName the name of the generated client class
     * @param documents  the parsed query documents
     * @return the client model
     * @throws ClientGenerationException if an operation cannot be generated
     */
    public ClientModel map(String clientName, List<Document> documents) throws ClientGenerationException {
        Map<String, FragmentDefinition> fragments = new LinkedHashMap<>();
        documents.stream()
                .flatMap(document -> document.getDefinitionsOfType(FragmentDefinition.class).stream())
                .forEach(fragment -> fragments.putIfAbsent(fragment.getName(), fragment));
        Map<String, GraphQLNamedType> usedTypes = new LinkedHashMap<>();
        Map<String, OperationModel> operations = new LinkedHashMap<>();
        for (Document document : documents) {
            for (OperationDefinition operation : document.getDefinitionsOfType(OperationDefinition.class)) {
                OperationModel model = operation(operation, fragments, usedTypes);
                if (operations.putIfAbsent(operation.getName(), model) != null) {
                    throw new ClientGenerationException(String.format(ERROR_DUPLICATE_OPERATION,
                            operation.getName()));
                }
            }
        }
        List<InputTypeModel> inputTypes = inputTypes(usedTypes.values());
        List<EnumModel> enums = enums(usedTypes.values());
        checkTypeNames(operations, inputTypes, enums);
        return new ClientModel(clientName, List.copyOf(operations.values()), inputTypes, enums);
    }

    // All generated types are written to types.bal, so their names must be unique
    private static void checkTypeNames(Map<String, OperationModel> operations, List<InputTypeModel> inputTypes,
                                       List<EnumModel> enums) throws ClientGenerationException {
        Map<String, String> owners = new LinkedHashMap<>();
        for (InputTypeModel inputType : inputTypes) {
            addSchemaType(owners, inputType.name(), String.format(INPUT_TYPE_OWNER, inputType.name()));
        }
        for (EnumModel anEnum : enums) {
            addSchemaType(owners, anEnum.name(), String.format(ENUM_OWNER, anEnum.name()));
        }
        for (Map.Entry<String, OperationModel> operation : operations.entrySet()) {
            String responseType = operation.getValue().responseType().name();
            String owner = owners.putIfAbsent(responseType, String.format(OPERATION_OWNER, operation.getKey()));
            if (owner != null) {
                throw new ClientGenerationException(String.format(ERROR_RESPONSE_TYPE_CLASH, operation.getKey(),
                        responseType, owner));
            }
        }
    }

    private static void addSchemaType(Map<String, String> owners, String name, String owner)
            throws ClientGenerationException {
        if (CLIENT_TYPES.contains(name)) {
            throw new ClientGenerationException(String.format(ERROR_CLIENT_TYPE_CLASH, name));
        }
        owners.put(name, owner);
    }

    private OperationModel operation(OperationDefinition operation, Map<String, FragmentDefinition> fragments,
                                     Map<String, GraphQLNamedType> usedTypes) throws ClientGenerationException {
        String name = operation.getName();
        if (name == null) {
            throw new ClientGenerationException(ERROR_UNNAMED_OPERATION);
        }
        if (name.equals(INIT_FUNCTION)) {
            throw new ClientGenerationException(ERROR_INIT_OPERATION);
        }
        OperationModel.Kind kind = switch (operation.getOperation()) {
            case QUERY -> OperationModel.Kind.QUERY;
            case MUTATION -> OperationModel.Kind.MUTATION;
            case SUBSCRIPTION -> throw new ClientGenerationException(String.format(ERROR_SUBSCRIPTION, name));
        };
        GraphQLObjectType rootType = kind == OperationModel.Kind.QUERY ? schema.getQueryType()
                : schema.getMutationType();
        if (rootType == null) {
            String kindName = kind.name().toLowerCase(Locale.ROOT);
            throw new ClientGenerationException(String.format(ERROR_NO_ROOT_TYPE, name, kindName, kindName));
        }
        List<ParameterModel> parameters = new ArrayList<>();
        for (VariableDefinition variable : operation.getVariableDefinitions()) {
            if (FUNCTION_LOCALS.contains(variable.getName())) {
                throw new ClientGenerationException(String.format(ERROR_RESERVED_VARIABLE, variable.getName(),
                        name, variable.getName()));
            }
            GraphQLType type = schemaType(variable.getType());
            addUsedTypes(type, usedTypes);
            parameters.add(new ParameterModel(TypeMapper.escapeName(variable.getName()), variable.getName(),
                    clientType(type), variable.getDefaultValue() == null ? NO_DEFAULT_VALUE
                    : DefinitionMapper.literal(variable.getDefaultValue())));
        }
        List<ParameterModel> ordered = Stream.concat(
                parameters.stream().filter(ClientModelMapper::isRequired),
                parameters.stream().filter(parameter -> !isRequired(parameter))).toList();
        ResponseTypeModel responseType = new ResponseTypeModel(responseTypeName(name),
                fields(operation.getSelectionSet(), rootType, fragments, usedTypes));
        return new OperationModel(TypeMapper.escapeName(name), kind, document(operation, fragments), ordered,
                responseType);
    }

    private List<ResponseFieldModel> fields(SelectionSet selectionSet, GraphQLFieldsContainer parent,
                                            Map<String, FragmentDefinition> fragments,
                                            Map<String, GraphQLNamedType> usedTypes)
            throws ClientGenerationException {
        return fields(selectionSet, parent, fragments, usedTypes, ALWAYS_SELECTED);
    }

    // A field under @include or @skip may be left out of the response, so it is optional, and so are the fields of
    // a fragment under them
    private List<ResponseFieldModel> fields(SelectionSet selectionSet, GraphQLFieldsContainer parent,
                                            Map<String, FragmentDefinition> fragments,
                                            Map<String, GraphQLNamedType> usedTypes, boolean conditional)
            throws ClientGenerationException {
        Map<String, ResponseFieldModel> fields = new LinkedHashMap<>();
        for (Selection<?> selection : selectionSet.getSelections()) {
            boolean optional = conditional || isConditional(selection);
            if (selection instanceof Field field) {
                ResponseFieldModel model = field(field, parent, fragments, usedTypes, optional);
                fields.merge(model.name(), model, ClientModelMapper::mergeFields);
            } else if (selection instanceof FragmentSpread spread) {
                FragmentDefinition fragment = fragments.get(spread.getName());
                if (fragment == null) {
                    throw new ClientGenerationException(String.format(ERROR_UNKNOWN_FRAGMENT, spread.getName()));
                }
                checkTypeCondition(fragment.getTypeCondition(), parent);
                addAll(fields, fields(fragment.getSelectionSet(), parent, fragments, usedTypes, optional));
            } else if (selection instanceof InlineFragment inlineFragment) {
                checkTypeCondition(inlineFragment.getTypeCondition(), parent);
                addAll(fields, fields(inlineFragment.getSelectionSet(), parent, fragments, usedTypes, optional));
            }
        }
        return List.copyOf(fields.values());
    }

    private static boolean isConditional(Selection<?> selection) {
        return selection instanceof DirectivesContainer<?> container && container.getDirectives().stream()
                .anyMatch(directive -> CONDITIONAL_DIRECTIVES.contains(directive.getName()));
    }

    private ResponseFieldModel field(Field field, GraphQLFieldsContainer parent,
                                     Map<String, FragmentDefinition> fragments,
                                     Map<String, GraphQLNamedType> usedTypes, boolean optional)
            throws ClientGenerationException {
        String responseName = TypeMapper.escapeName(field.getAlias() != null ? field.getAlias() : field.getName());
        if (TYPENAME_FIELD.equals(field.getName())) {
            return new ResponseFieldModel(responseName, TYPENAME_TYPE, NO_SELECTION, optional);
        }
        GraphQLFieldDefinition definition = parent.getFieldDefinition(field.getName());
        if (definition == null) {
            throw new ClientGenerationException(String.format(ERROR_UNKNOWN_FIELD, field.getName(),
                    parent.getName()));
        }
        addUsedTypes(definition.getType(), usedTypes);
        TypeModel type = clientType(definition.getType());
        if (field.getSelectionSet() == null) {
            return new ResponseFieldModel(responseName, type, NO_SELECTION, optional);
        }
        GraphQLNamedType fieldType = GraphQLTypeUtil.unwrapAll(definition.getType());
        if (!(fieldType instanceof GraphQLFieldsContainer container)) {
            throw new ClientGenerationException(String.format(ERROR_POLYMORPHIC_SELECTION, fieldType.getName(),
                    parent.getName()));
        }
        return new ResponseFieldModel(responseName, type, new ResponseTypeModel(NO_NAME,
                fields(field.getSelectionSet(), container, fragments, usedTypes)), optional);
    }

    private void checkTypeCondition(TypeName typeCondition, GraphQLFieldsContainer parent)
            throws ClientGenerationException {
        if (typeCondition == null || typeCondition.getName().equals(parent.getName())) {
            return;
        }
        if (parent instanceof GraphQLObjectType objectType && objectType.getInterfaces().stream()
                .anyMatch(anInterface -> anInterface.getName().equals(typeCondition.getName()))) {
            return;
        }
        throw new ClientGenerationException(String.format(ERROR_POLYMORPHIC_SELECTION, typeCondition.getName(),
                parent.getName()));
    }

    private static void addAll(Map<String, ResponseFieldModel> fields, List<ResponseFieldModel> more) {
        more.forEach(field -> fields.merge(field.name(), field, ClientModelMapper::mergeFields));
    }

    // A field selected more than once is only optional if every selection of it is
    private static ResponseFieldModel mergeFields(ResponseFieldModel first, ResponseFieldModel second) {
        boolean optional = first.optional() && second.optional();
        if (first.selection() == null || second.selection() == null) {
            return new ResponseFieldModel(first.name(), first.type(), first.selection(), optional);
        }
        Map<String, ResponseFieldModel> fields = new LinkedHashMap<>();
        addAll(fields, first.selection().fields());
        addAll(fields, second.selection().fields());
        return new ResponseFieldModel(first.name(), first.type(),
                new ResponseTypeModel(NO_NAME, List.copyOf(fields.values())), optional);
    }

    private GraphQLType schemaType(Type<?> type) throws ClientGenerationException {
        if (type instanceof NonNullType nonNullType) {
            return GraphQLNonNull.nonNull(schemaType(nonNullType.getType()));
        }
        if (type instanceof ListType listType) {
            return GraphQLList.list(schemaType(listType.getType()));
        }
        String name = ((TypeName) type).getName();
        GraphQLType namedType = schema.getType(name);
        if (namedType == null) {
            throw new ClientGenerationException(String.format(ERROR_UNKNOWN_TYPE, name));
        }
        return namedType;
    }

    private static TypeModel clientType(GraphQLType type) {
        return TypeMapper.map(type, Scalar.ID.getBallerinaType(), CUSTOM_SCALAR_TYPE);
    }

    // A parameter with a default value or a nullable type can be left out when calling the function
    private static boolean isRequired(ParameterModel parameter) {
        return parameter.defaultValue() == null && !parameter.type().nullable();
    }

    private static void addUsedTypes(GraphQLType type, Map<String, GraphQLNamedType> usedTypes) {
        GraphQLNamedType namedType = GraphQLTypeUtil.unwrapAll(type);
        if (!(namedType instanceof GraphQLInputObjectType || namedType instanceof GraphQLEnumType)
                || usedTypes.putIfAbsent(namedType.getName(), namedType) != null) {
            return;
        }
        if (namedType instanceof GraphQLInputObjectType inputType) {
            inputType.getFields().forEach(field -> addUsedTypes(field.getType(), usedTypes));
        }
    }

    private static List<InputTypeModel> inputTypes(Iterable<GraphQLNamedType> types) {
        List<InputTypeModel> inputTypes = new ArrayList<>();
        for (GraphQLNamedType type : types) {
            if (type instanceof GraphQLInputObjectType inputType) {
                inputTypes.add(DefinitionMapper.inputType(inputType, field -> clientType(field.getType())));
            }
        }
        return inputTypes;
    }

    private static List<EnumModel> enums(Iterable<GraphQLNamedType> types) {
        List<EnumModel> enums = new ArrayList<>();
        for (GraphQLNamedType type : types) {
            if (type instanceof GraphQLEnumType enumType) {
                enums.add(DefinitionMapper.enumType(enumType));
            }
        }
        return enums;
    }

    private static String document(OperationDefinition operation, Map<String, FragmentDefinition> fragments) {
        Set<String> used = new LinkedHashSet<>();
        collectFragments(operation.getSelectionSet(), fragments, used);
        return Stream.concat(Stream.of(AstPrinter.printAst(operation)),
                        used.stream().map(fragments::get).map(AstPrinter::printAst))
                .collect(Collectors.joining(DOCUMENT_SEPARATOR));
    }

    private static void collectFragments(SelectionSet selectionSet, Map<String, FragmentDefinition> fragments,
                                         Set<String> used) {
        if (selectionSet == null) {
            return;
        }
        for (Selection<?> selection : selectionSet.getSelections()) {
            if (selection instanceof Field field) {
                collectFragments(field.getSelectionSet(), fragments, used);
            } else if (selection instanceof InlineFragment inlineFragment) {
                collectFragments(inlineFragment.getSelectionSet(), fragments, used);
            } else if (selection instanceof FragmentSpread spread && used.add(spread.getName())
                    && fragments.containsKey(spread.getName())) {
                collectFragments(fragments.get(spread.getName()).getSelectionSet(), fragments, used);
            }
        }
    }

    private static String responseTypeName(String operationName) {
        return Character.toUpperCase(operationName.charAt(0)) + operationName.substring(1) + RESPONSE_SUFFIX;
    }
}
