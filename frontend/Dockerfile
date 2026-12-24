FROM node:22-alpine AS build
WORKDIR /workspace/frontend

COPY frontend/package*.json ./
RUN npm ci

COPY docs/edd/tokens.css /workspace/docs/edd/tokens.css
COPY frontend/ /workspace/frontend/

ARG VITE_API_BASE_URL=""
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL
RUN npm run build

FROM nginx:1.27-alpine AS runtime
COPY frontend/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/frontend/dist /usr/share/nginx/html

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
