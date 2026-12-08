import ballerina/graphql;

public isolated client class {{name}} {
    final graphql:Client graphqlClient;{{apiKeysField}}

    public isolated function init({{initParameters}}) returns graphql:ClientError? {
        self.graphqlClient = check new (serviceUrl, toClientConfiguration(config));{{apiKeysInit}}
    }{{functions}}
}

isolated function toClientConfiguration(ConnectionConfig config) returns graphql:ClientConfiguration {
    var {http1Settings, ...otherSettings} = config;
    graphql:ClientConfiguration clientConfig = {...otherSettings};
    if http1Settings is ClientHttp1Settings {
        clientConfig.http1Settings = {...http1Settings};
    }
    return clientConfig;
}
