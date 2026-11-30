/*
 * Copyright (c) 2022, WSO2 LLC. (http://www.wso2.org). All Rights Reserved.
 *
 * WSO2 LLC. licenses this file to you under the Apache License,
 * Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package io.ballerina.graphql.schema.generator;

import io.ballerina.graphql.schema.SchemaFileName;
import io.ballerina.graphql.schema.SchemaProject;
import io.ballerina.graphql.schema.diagnostic.SchemaDiagnosticMessages;
import io.ballerina.graphql.schema.exception.SchemaGenerationException;
import io.ballerina.graphql.schema.generator.GraphqlServiceFinder.GraphqlService;
import io.ballerina.stdlib.graphql.commons.types.Schema;
import io.ballerina.stdlib.graphql.commons.types.Type;
import io.ballerina.stdlib.graphql.commons.types.TypeKind;
import io.ballerina.stdlib.graphql.commons.utils.SdlSchemaStringGenerator;
import org.apache.commons.io.FilenameUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static io.ballerina.graphql.schema.generator.GraphqlServiceFinder.formatBasePath;

/**
 * This class implements the GraphQL SDL schema generation.
 */
public class SdlSchemaGenerator {

    private static final String ERROR_INVALID_SCHEMA_STRING = "Invalid schema string found";
    private static final String ERROR_CANNOT_READ_SCHEMA_STRING = "Cannot read decoded schema string";
    private static final String ROOT_BASE_PATH = "/";
    private static final String UNIQUE_NAME_SEPARATOR = "_";
    // The order the types are printed in after the root operation types (#6441).
    private static final List<TypeKind> TYPE_KIND_ORDER = List.of(TypeKind.INTERFACE, TypeKind.OBJECT,
            TypeKind.INPUT_OBJECT, TypeKind.ENUM, TypeKind.UNION, TypeKind.SCALAR);

    private SdlSchemaGenerator() {}

    public static List<SdlSchema> generateSchemaDefinitions(SchemaProject project, String serviceBasePath)
            throws SchemaGenerationException {
        return generateSdlSchema(project, serviceBasePath);
    }

    private static List<SdlSchema> generateSdlSchema(SchemaProject project, String serviceBasePath)
            throws SchemaGenerationException {
        List<NamedService> namedServices = nameServices(GraphqlServiceFinder.find(project));
        List<NamedService> servicesToGenerate = namedServices;
        if (serviceBasePath != null) {
            // A service object has no base path, so it is skipped when a service base path is given.
            List<NamedService> services = namedServices.stream()
                    .filter(namedService -> !namedService.service().serviceObject())
                    .toList();
            servicesToGenerate = services.stream()
                    .filter(namedService -> formatBasePath(serviceBasePath).equals(namedService.service().basePath()))
                    .toList();
            if (servicesToGenerate.isEmpty()) {
                // A root service has an empty base path, so it is listed as "/".
                List<String> availableServices = services.stream()
                        .map(namedService -> namedService.service().basePath())
                        .map(basePath -> basePath.isEmpty() ? ROOT_BASE_PATH : basePath)
                        .toList();
                throw new SchemaGenerationException(SchemaDiagnosticMessages.SDL_SCHEMA_101, null, serviceBasePath,
                        availableServices.toString());
            }
        }
        List<SdlSchema> outputs = new ArrayList<>();
        for (NamedService namedService : servicesToGenerate) {
            Schema schemaObject = decodeSchema(namedService.service().encodedSchema());
            orderTypes(schemaObject);
            outputs.add(new SdlSchema(namedService.fileName(), SdlSchemaStringGenerator.generate(schemaObject)));
        }
        return outputs;
    }

    // Every service is named before --service filters them, so a service gets the same file name in a filtered run
    // as in a full run, and writing one service can't overwrite the schema of another.
    private static List<NamedService> nameServices(List<GraphqlService> services) {
        List<NamedService> namedServices = new ArrayList<>();
        Set<String> usedFileNames = new HashSet<>();
        for (GraphqlService service : services) {
            String fileName = SchemaFileName.of(service.filePath(), service.basePath(), service.listenerName());
            namedServices.add(new NamedService(uniqueFileName(fileName, usedFileNames), service));
        }
        return namedServices;
    }

    private record NamedService(String fileName, GraphqlService service) {
    }

    // Two services can still get the same file name, e.g. "/" in main.bal and "/main", or the same base path and
    // listener in two files, and names that differ only in case are the same file on some file systems. A number is
    // added until the name is free, in the order the services are found, so no schema is lost.
    private static String uniqueFileName(String fileName, Set<String> usedFileNames) {
        String baseName = FilenameUtils.removeExtension(fileName);
        String extension = FilenameUtils.EXTENSION_SEPARATOR + FilenameUtils.getExtension(fileName);
        String uniqueName = fileName;
        for (int number = 1; !usedFileNames.add(uniqueName.toLowerCase(Locale.ROOT)); number++) {
            uniqueName = baseName + UNIQUE_NAME_SEPARATOR + number + extension;
        }
        return uniqueName;
    }

    private static Schema decodeSchema(String encodedSchema) throws SchemaGenerationException {
        if (encodedSchema == null || encodedSchema.isBlank()) {
            throw new SchemaGenerationException(SchemaDiagnosticMessages.SDL_SCHEMA_102, null,
                    ERROR_INVALID_SCHEMA_STRING);
        }
        byte[] decodedSchema = Base64.getDecoder().decode(encodedSchema.getBytes(StandardCharsets.UTF_8));
        try (ObjectInputStream inputStream = new ObjectInputStream(new ByteArrayInputStream(decodedSchema))) {
            return (Schema) inputStream.readObject();
        } catch (IOException | ClassNotFoundException e) {
            throw new SchemaGenerationException(SchemaDiagnosticMessages.SDL_SCHEMA_102, null,
                    ERROR_CANNOT_READ_SCHEMA_STRING);
        }
    }

    // The schema is printed in the order of its types, so they are ordered as Query, Mutation and Subscription
    // first and then by kind. Types of the same kind keep the order the GraphQL compiler plugin added them in.
    private static void orderTypes(Schema schema) {
        Map<String, Type> types = schema.getTypes();
        Map<String, Type> orderedTypes = new LinkedHashMap<>();
        for (Type rootType : new Type[]{schema.getQueryType(), schema.getMutationType(),
                schema.getSubscriptionType()}) {
            if (rootType != null) {
                orderedTypes.put(rootType.getName(), rootType);
            }
        }
        for (TypeKind kind : TYPE_KIND_ORDER) {
            types.forEach((name, type) -> {
                if (type.getKind() == kind) {
                    orderedTypes.putIfAbsent(name, type);
                }
            });
        }
        // Keeps any kind not in TYPE_KIND_ORDER. The root types are already placed first by the loop above.
        types.forEach(orderedTypes::putIfAbsent);
        // Schema has no setter for its types, and addType creates a new type, so the map is reordered in place.
        // It is a LinkedHashMap in graphql-commons, and the schema is decoded for this service only.
        types.clear();
        types.putAll(orderedTypes);
    }
}
