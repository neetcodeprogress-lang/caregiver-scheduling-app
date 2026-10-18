# Production build served by nginx. URLs are baked in at build time:
#   docker build --build-arg VITE_KEYCLOAK_URL=https://... --build-arg VITE_API_URL=https://... .
FROM node:26-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY index.html vite.config.js ./
COPY public public
COPY src src
ARG VITE_KEYCLOAK_URL=http://localhost:8080/
ARG VITE_KEYCLOAK_REALM=caregiver-parent
ARG VITE_KEYCLOAK_CLIENT_ID=caregiver-ui-client
ARG VITE_API_URL=http://localhost:8181
RUN npm run build

FROM nginx:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
