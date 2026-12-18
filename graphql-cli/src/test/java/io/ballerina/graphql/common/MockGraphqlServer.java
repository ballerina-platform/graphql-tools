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

package io.ballerina.graphql.common;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import graphql.ExecutionResult;
import graphql.GraphQL;
import graphql.introspection.IntrospectionQuery;
import graphql.schema.GraphQLSchema;
import graphql.schema.idl.RuntimeWiring;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.SchemaParser;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A local HTTP server that stands in for remote schema sources in tests, so no test depends on a public endpoint.
 * Each path answers with a fixed status and body; paths with no response answer with 404.
 */
public class MockGraphqlServer implements AutoCloseable {

    private final HttpServer server;
    private final AtomicReference<Headers> lastRequestHeaders = new AtomicReference<>();

    public MockGraphqlServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
    }

    /**
     * Makes the given path answer with the given status and body.
     */
    public MockGraphqlServer respond(String path, int statusCode, String body) {
        server.createContext(path, exchange -> {
            lastRequestHeaders.set(exchange.getRequestHeaders());
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        return this;
    }

    /**
     * Makes the given path answer like a GraphQL endpoint serving the given SDL, i.e. with its introspection result.
     */
    public MockGraphqlServer respondWithIntrospection(String path, String sdl) {
        GraphQLSchema schema = new SchemaGenerator().makeExecutableSchema(new SchemaParser().parse(sdl),
                RuntimeWiring.MOCKED_WIRING);
        ExecutionResult result = GraphQL.newGraphQL(schema).build().execute(IntrospectionQuery.INTROSPECTION_QUERY);
        return respond(path, 200, new JSONObject(result.toSpecification()).toString());
    }

    public String url(String path) {
        return "http://localhost:" + server.getAddress().getPort() + path;
    }

    /**
     * Returns the first value of the given header in the last request received, or null.
     */
    public String lastRequestHeader(String name) {
        Headers headers = lastRequestHeaders.get();
        return headers == null ? null : headers.getFirst(name);
    }

    public void clearLastRequest() {
        lastRequestHeaders.set(null);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
