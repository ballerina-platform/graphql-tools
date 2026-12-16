import ballerina/graphql;

public isolated client class {{name}} {
    final graphql:Client graphqlClient;
    final readonly & map<string|string[]> headers;

    public isolated function init(string serviceUrl, ConnectionConfig config = {}) returns graphql:ClientError? {
        self.graphqlClient = check new (serviceUrl, toClientConfiguration(config));
        self.headers = (config?.headers ?: {}).cloneReadOnly();
    }{{functions}}
}

isolated function toClientConfiguration(ConnectionConfig config) returns graphql:ClientConfiguration {
    var {headers: _, ...clientConfig} = config;
    return clientConfig;
}
