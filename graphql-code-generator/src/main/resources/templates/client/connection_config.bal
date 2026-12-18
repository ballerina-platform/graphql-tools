import ballerina/graphql;

# Client configuration details.
@display {label: "Connection Config"}
public type ConnectionConfig record {|
    *graphql:ClientConfiguration;
    # Headers sent with every request, such as an `Authorization` header or an API key
    map<string|string[]> headers?;
|};
