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
    var {http1Settings, headers: _, ...otherSettings} = config;
    graphql:ClientConfiguration clientConfig = {...otherSettings};
    if http1Settings is ClientHttp1Settings {
        clientConfig.http1Settings = {...http1Settings};
    }
    return clientConfig;
}
