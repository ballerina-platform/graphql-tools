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

package io.ballerina.graphql.schema.generator;

import io.ballerina.compiler.api.SemanticModel;
import io.ballerina.compiler.api.symbols.ServiceDeclarationSymbol;
import io.ballerina.compiler.api.symbols.Symbol;
import io.ballerina.compiler.api.symbols.SymbolKind;
import io.ballerina.compiler.syntax.tree.AnnotationNode;
import io.ballerina.compiler.syntax.tree.BasicLiteralNode;
import io.ballerina.compiler.syntax.tree.BinaryExpressionNode;
import io.ballerina.compiler.syntax.tree.BindingPatternNode;
import io.ballerina.compiler.syntax.tree.BracedExpressionNode;
import io.ballerina.compiler.syntax.tree.CaptureBindingPatternNode;
import io.ballerina.compiler.syntax.tree.CheckExpressionNode;
import io.ballerina.compiler.syntax.tree.ExplicitNewExpressionNode;
import io.ballerina.compiler.syntax.tree.ExpressionNode;
import io.ballerina.compiler.syntax.tree.FieldAccessExpressionNode;
import io.ballerina.compiler.syntax.tree.FunctionArgumentNode;
import io.ballerina.compiler.syntax.tree.FunctionCallExpressionNode;
import io.ballerina.compiler.syntax.tree.ImplicitNewExpressionNode;
import io.ballerina.compiler.syntax.tree.MappingConstructorExpressionNode;
import io.ballerina.compiler.syntax.tree.MappingFieldNode;
import io.ballerina.compiler.syntax.tree.MetadataNode;
import io.ballerina.compiler.syntax.tree.ModulePartNode;
import io.ballerina.compiler.syntax.tree.ModuleVariableDeclarationNode;
import io.ballerina.compiler.syntax.tree.NamedArgumentNode;
import io.ballerina.compiler.syntax.tree.Node;
import io.ballerina.compiler.syntax.tree.ObjectConstructorExpressionNode;
import io.ballerina.compiler.syntax.tree.ParenthesizedArgList;
import io.ballerina.compiler.syntax.tree.PositionalArgumentNode;
import io.ballerina.compiler.syntax.tree.QualifiedNameReferenceNode;
import io.ballerina.compiler.syntax.tree.ServiceDeclarationNode;
import io.ballerina.compiler.syntax.tree.SimpleNameReferenceNode;
import io.ballerina.compiler.syntax.tree.SyntaxKind;
import io.ballerina.graphql.schema.SchemaProject;
import io.ballerina.graphql.schema.SchemaProject.SchemaDocument;
import io.ballerina.graphql.schema.diagnostic.SchemaDiagnosticMessages;
import io.ballerina.graphql.schema.exception.SchemaGenerationException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static io.ballerina.stdlib.graphql.commons.utils.TypeUtils.removeEscapeCharacter;
import static io.ballerina.stdlib.graphql.commons.utils.Utils.hasGraphqlListener;
import static io.ballerina.stdlib.graphql.commons.utils.Utils.isGraphQLServiceObjectDeclaration;
import static io.ballerina.stdlib.graphql.commons.utils.Utils.isGraphqlModuleSymbol;

/**
 * Finds the GraphQL services in a compiled Ballerina file and reads the encoded schema of each one.
 */
final class GraphqlServiceFinder {

    private static final String ROOT_BASE_PATH = "/";
    private static final String NO_BASE_PATH = "";
    private static final String NO_NAME = "";
    private static final String NAME_SEPARATOR = "_";
    private static final String PLUS_WORD = "plus";
    private static final String MINUS_WORD = "minus";
    private static final String LISTEN_TO_PARAMETER = "listenTo";
    private static final String SCHEMA_STRING_FIELD = "schemaString";
    private static final String SERVICE_CONFIG_IDENTIFIER = "ServiceConfig";
    private static final String ERROR_MISSING_ANNOTATION = "Annotation is missing in GraphQL service";
    private static final String ERROR_MISSING_SERVICE_CONFIG = "GraphQL SchemaConfig annotation is missing";
    private static final String ERROR_MISSING_SCHEMA_STRING =
            "'schemaString' field is missing in GraphQL ServiceConfig";

    /**
     * A GraphQL service found in the file.
     *
     * @param basePath      the base path, empty for the root path and for a service object
     * @param name          the port or listener name written in the service declaration, or the variable name of a
     *                      service object, empty if there is none
     * @param encodedSchema the encoded schema the GraphQL compiler plugin added to the service
     * @param serviceObject whether the service is a service object assigned to a module-level variable
     * @param filePath      the path of the Ballerina file that holds the service
     */
    record GraphqlService(String basePath, String name, String encodedSchema, boolean serviceObject,
                          String filePath) {
    }

    private GraphqlServiceFinder() {
    }

    /**
     * Finds the GraphQL services of every file, in the order they are declared.
     *
     * @param project the compiled Ballerina source
     * @return the GraphQL services
     * @throws SchemaGenerationException if a service has no encoded schema
     */
    static List<GraphqlService> find(SchemaProject project) throws SchemaGenerationException {
        List<GraphqlService> services = new ArrayList<>();
        for (SchemaDocument document : project.documents()) {
            services.addAll(find(document));
        }
        return services;
    }

    private static List<GraphqlService> find(SchemaDocument document) throws SchemaGenerationException {
        List<GraphqlService> services = new ArrayList<>();
        String filePath = document.syntaxTree().filePath();
        ModulePartNode modulePartNode = document.syntaxTree().rootNode();
        for (Node member : modulePartNode.members()) {
            if (member.kind() == SyntaxKind.SERVICE_DECLARATION) {
                ServiceDeclarationNode serviceNode = (ServiceDeclarationNode) member;
                if (isGraphqlService(serviceNode, document.semanticModel())) {
                    services.add(new GraphqlService(getBasePath(serviceNode), getListenerName(serviceNode),
                            getSchemaString(serviceNode, document.semanticModel()), false, filePath));
                }
            } else if (member.kind() == SyntaxKind.MODULE_VAR_DECL) {
                ModuleVariableDeclarationNode variableNode = (ModuleVariableDeclarationNode) member;
                Optional<ObjectConstructorExpressionNode> serviceObject = getServiceObject(variableNode);
                if (serviceObject.isPresent()) {
                    services.add(new GraphqlService(NO_BASE_PATH, getVariableName(variableNode),
                            getSchemaString(serviceObject.get(), document.semanticModel()), true, filePath));
                }
            }
        }
        return services;
    }

    /**
     * Formats a base path the same way the base paths of the found services are formatted.
     *
     * @param basePath the base path
     * @return an empty string for the root path, otherwise the base path as it is
     */
    static String formatBasePath(String basePath) {
        if (ROOT_BASE_PATH.equals(basePath)) {
            return NO_BASE_PATH;
        }
        return basePath;
    }

    private static boolean isGraphqlService(ServiceDeclarationNode serviceNode, SemanticModel semanticModel) {
        Optional<Symbol> symbol = semanticModel.symbol(serviceNode);
        if (symbol.isEmpty() || symbol.get().kind() != SymbolKind.SERVICE_DECLARATION) {
            return false;
        }
        return hasGraphqlListener((ServiceDeclarationSymbol) symbol.get());
    }

    private static Optional<ObjectConstructorExpressionNode> getServiceObject(
            ModuleVariableDeclarationNode variableNode) {
        if (!isGraphQLServiceObjectDeclaration(variableNode) || variableNode.initializer().isEmpty()) {
            return Optional.empty();
        }
        ExpressionNode initializer = variableNode.initializer().get();
        if (initializer.kind() != SyntaxKind.OBJECT_CONSTRUCTOR) {
            return Optional.empty();
        }
        return Optional.of((ObjectConstructorExpressionNode) initializer);
    }

    // A service object gets its base path and listener only when it is attached at runtime, so its variable name is
    // the only fixed name in the code.
    private static String getVariableName(ModuleVariableDeclarationNode variableNode) {
        BindingPatternNode bindingPattern = variableNode.typedBindingPattern().bindingPattern();
        if (bindingPattern.kind() != SyntaxKind.CAPTURE_BINDING_PATTERN) {
            return NO_NAME;
        }
        return ((CaptureBindingPatternNode) bindingPattern).variableName().text();
    }

    private static String getBasePath(ServiceDeclarationNode serviceNode) {
        StringBuilder basePath = new StringBuilder();
        for (Node pathNode : serviceNode.absoluteResourcePath()) {
            basePath.append(removeEscapeCharacter(pathNode.toString()));
        }
        return formatBasePath(basePath.toString().trim());
    }

    // The schema is generated without running the service, so the port is named as it is written: a literal port by
    // its value, and a variable or a listener by its name.
    private static String getListenerName(ServiceDeclarationNode serviceNode) {
        // A GraphQL service can only have one listener (the compiler rejects more), so the first expression is it.
        return getListenerName(serviceNode.expressions().get(0)).orElse(NO_NAME);
    }

    private static Optional<String> getListenerName(ExpressionNode listener) {
        return switch (listener.kind()) {
            case EXPLICIT_NEW_EXPRESSION ->
                    getListenTo(((ExplicitNewExpressionNode) listener).parenthesizedArgList())
                            .flatMap(GraphqlServiceFinder::getName);
            case IMPLICIT_NEW_EXPRESSION -> ((ImplicitNewExpressionNode) listener).parenthesizedArgList()
                    .flatMap(GraphqlServiceFinder::getListenTo)
                    .flatMap(GraphqlServiceFinder::getName);
            default -> getName(listener);
        };
    }

    // The port or HTTP listener is the first argument, or the listenTo argument when it is passed by name.
    private static Optional<ExpressionNode> getListenTo(ParenthesizedArgList argumentList) {
        for (FunctionArgumentNode argument : argumentList.arguments()) {
            if (argument.kind() == SyntaxKind.POSITIONAL_ARG) {
                return Optional.of(((PositionalArgumentNode) argument).expression());
            }
            if (argument.kind() == SyntaxKind.NAMED_ARG) {
                NamedArgumentNode namedArgument = (NamedArgumentNode) argument;
                if (LISTEN_TO_PARAMETER.equals(namedArgument.argumentName().name().text())) {
                    return Optional.of(namedArgument.expression());
                }
            }
        }
        return Optional.empty();
    }

    // Common port forms are named by the names in them: check getPort() as getPort, config.port as config_port and
    // port + 1 as port_plus_1. Module prefixes and function arguments are kept, so cfg:port and other:port, or
    // getPort("orders") and getPort("books"), get different names. Any other expression, such as a ternary, has no
    // name.
    private static Optional<String> getName(ExpressionNode expression) {
        return switch (expression.kind()) {
            case NUMERIC_LITERAL -> Optional.of(((BasicLiteralNode) expression).literalToken().text());
            case STRING_LITERAL -> Optional.of(getStringValue((BasicLiteralNode) expression));
            case SIMPLE_NAME_REFERENCE -> Optional.of(((SimpleNameReferenceNode) expression).name().text());
            case QUALIFIED_NAME_REFERENCE -> getQualifiedName((QualifiedNameReferenceNode) expression);
            case CHECK_EXPRESSION -> getName(((CheckExpressionNode) expression).expression());
            case BRACED_EXPRESSION -> getName(((BracedExpressionNode) expression).expression());
            case FUNCTION_CALL -> getFunctionCallName((FunctionCallExpressionNode) expression);
            case FIELD_ACCESS -> getFieldAccessName((FieldAccessExpressionNode) expression);
            case BINARY_EXPRESSION -> getBinaryExpressionName((BinaryExpressionNode) expression);
            default -> Optional.empty();
        };
    }

    // The quotes are not part of the name.
    private static String getStringValue(BasicLiteralNode stringLiteral) {
        String text = stringLiteral.literalToken().text();
        return text.substring(1, text.length() - 1);
    }

    private static Optional<String> getQualifiedName(QualifiedNameReferenceNode qualifiedName) {
        return Optional.of(qualifiedName.modulePrefix().text() + NAME_SEPARATOR + qualifiedName.identifier().text());
    }

    private static Optional<String> getFunctionCallName(FunctionCallExpressionNode functionCall) {
        List<Optional<String>> names = new ArrayList<>();
        names.add(getName(functionCall.functionName()));
        for (FunctionArgumentNode argument : functionCall.arguments()) {
            names.add(getArgumentValue(argument).flatMap(GraphqlServiceFinder::getName));
        }
        return joinNames(names);
    }

    // A rest argument has no single value to name.
    private static Optional<ExpressionNode> getArgumentValue(FunctionArgumentNode argument) {
        return switch (argument.kind()) {
            case POSITIONAL_ARG -> Optional.of(((PositionalArgumentNode) argument).expression());
            case NAMED_ARG -> Optional.of(((NamedArgumentNode) argument).expression());
            default -> Optional.empty();
        };
    }

    private static Optional<String> getFieldAccessName(FieldAccessExpressionNode fieldAccess) {
        return joinNames(List.of(getName(fieldAccess.expression()), getName(fieldAccess.fieldName())));
    }

    // The operator is written as a word, so port + 1 doesn't look like the number added to a clashing file name.
    private static Optional<String> getBinaryExpressionName(BinaryExpressionNode binaryExpression) {
        String operator = switch (binaryExpression.operator().kind()) {
            case PLUS_TOKEN -> PLUS_WORD;
            case MINUS_TOKEN -> MINUS_WORD;
            default -> null;
        };
        if (operator == null || !(binaryExpression.lhsExpr() instanceof ExpressionNode left)
                || !(binaryExpression.rhsExpr() instanceof ExpressionNode right)) {
            return Optional.empty();
        }
        return joinNames(List.of(getName(left), Optional.of(operator), getName(right)));
    }

    // A name made of several parts exists only when every part has a name.
    private static Optional<String> joinNames(List<Optional<String>> names) {
        List<String> parts = new ArrayList<>();
        for (Optional<String> name : names) {
            if (name.isEmpty()) {
                return Optional.empty();
            }
            parts.add(name.get());
        }
        return Optional.of(String.join(NAME_SEPARATOR, parts));
    }

    private static String getSchemaString(ServiceDeclarationNode serviceNode, SemanticModel semanticModel)
            throws SchemaGenerationException {
        Optional<MetadataNode> metadata = serviceNode.metadata();
        if (metadata.isPresent() && !metadata.get().annotations().isEmpty()) {
            for (AnnotationNode annotationNode : metadata.get().annotations()) {
                if (isGraphqlServiceConfig(annotationNode, semanticModel) && annotationNode.annotValue().isPresent()) {
                    return getSchemaStringField(annotationNode.annotValue().get());
                }
            }
            throw new SchemaGenerationException(SchemaDiagnosticMessages.SDL_SCHEMA_102, null,
                    ERROR_MISSING_SERVICE_CONFIG);
        }
        throw new SchemaGenerationException(SchemaDiagnosticMessages.SDL_SCHEMA_102, null, ERROR_MISSING_ANNOTATION);
    }

    private static String getSchemaString(ObjectConstructorExpressionNode serviceObject,
                                          SemanticModel semanticModel) throws SchemaGenerationException {
        for (AnnotationNode annotationNode : serviceObject.annotations()) {
            if (isGraphqlServiceConfig(annotationNode, semanticModel) && annotationNode.annotValue().isPresent()) {
                return getSchemaStringField(annotationNode.annotValue().get());
            }
        }
        throw new SchemaGenerationException(SchemaDiagnosticMessages.SDL_SCHEMA_102, null, ERROR_MISSING_ANNOTATION);
    }

    private static String getSchemaStringField(MappingConstructorExpressionNode annotationValue)
            throws SchemaGenerationException {
        for (MappingFieldNode field : annotationValue.fields()) {
            if (field.children().get(0).toString().contains(SCHEMA_STRING_FIELD)) {
                String schemaString = field.children().get(2).toString();
                return schemaString.substring(1, schemaString.length() - 1);
            }
        }
        throw new SchemaGenerationException(SchemaDiagnosticMessages.SDL_SCHEMA_102, null,
                ERROR_MISSING_SCHEMA_STRING);
    }

    // The annotation is identified by its module, since a file can import ballerina/graphql with another prefix.
    private static boolean isGraphqlServiceConfig(AnnotationNode annotationNode, SemanticModel semanticModel) {
        Optional<Symbol> symbol = semanticModel.symbol(annotationNode);
        return symbol.isPresent() && symbol.get().kind() == SymbolKind.ANNOTATION
                && isGraphqlModuleSymbol(symbol.get())
                && symbol.get().getName().filter(SERVICE_CONFIG_IDENTIFIER::equals).isPresent();
    }
}
