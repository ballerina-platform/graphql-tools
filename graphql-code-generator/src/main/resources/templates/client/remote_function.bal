remote isolated function {{name}}({{parameters}}) returns {{responseType}}|graphql:ClientError {
    return self.graphqlClient->{{method}}({{arguments}});
}
