# Production build served by nginx. URLs are baked in at build time:
#   docker build --build-arg REACT_APP_KEYCLOAK_URL=https://... --build-arg REACT_APP_API_URL=https://... .
FROM node:26-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY public public
COPY src src
ARG REACT_APP_KEYCLOAK_URL=http://localhost:8080/
ARG REACT_APP_KEYCLOAK_REALM=caregiver-parent
ARG REACT_APP_KEYCLOAK_CLIENT_ID=caregiver-ui-client
ARG REACT_APP_API_URL=http://localhost:8181
RUN npm run build

FROM nginx:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/build /usr/share/nginx/html
