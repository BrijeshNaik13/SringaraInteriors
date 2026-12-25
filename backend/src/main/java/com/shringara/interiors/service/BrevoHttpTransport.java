package com.shringara.interiors.service;

import java.io.IOException;
import java.net.http.HttpRequest;

interface BrevoHttpTransport {
    int send(HttpRequest request) throws IOException, InterruptedException;
}
