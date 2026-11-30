# Architectural Overview

sample-api is organised in layers: 2 controllers, 2 services, 2 repositories, 4 data transfer objects, 4 entities/models. It exposes 6 HTTP endpoints.

## Layer diagram

Arrows are dependencies injected through fields or constructors.

```mermaid
flowchart TB
  subgraph CONTROLLER["Controllers"]
    n_CustomerController["CustomerController"]
    n_OrderController["OrderController"]
  end
  subgraph SERVICE["Services"]
    n_CustomerService["CustomerService"]
    n_OrderService["OrderService"]
  end
  subgraph REPOSITORY["Repositories"]
    n_CustomerRepository["CustomerRepository"]
    n_OrderRepository["OrderRepository"]
  end
  subgraph DTO["Data Transfer Objects"]
    n_CreateOrderRequest["CreateOrderRequest"]
    n_CustomerResponse["CustomerResponse"]
    n_OrderItemRequest["OrderItemRequest"]
    n_OrderResponse["OrderResponse"]
  end
  subgraph ENTITY["Entities/Models"]
    n_Customer["Customer"]
    n_Order["Order"]
    n_OrderItem["OrderItem"]
    n_OrderStatus["OrderStatus"]
  end
  subgraph OTHER["Other"]
    n_BusinessException["BusinessException"]
    n_NotFoundException["NotFoundException"]
  end
  n_CreateOrderRequest --> n_OrderItemRequest
  n_CustomerController --> n_CustomerService
  n_CustomerService --> n_CustomerRepository
  n_Order --> n_Customer
  n_Order --> n_OrderItem
  n_Order --> n_OrderStatus
  n_OrderController --> n_OrderService
  n_OrderItem --> n_Order
  n_OrderResponse --> n_OrderStatus
  n_OrderService --> n_CustomerRepository
  n_OrderService --> n_OrderRepository
```

## Layer inventory

| Layer | Components |
|---|---|
| Controllers | `CustomerController`, `OrderController` |
| Services | `CustomerService`, `OrderService` |
| Repositories | `CustomerRepository`, `OrderRepository` |
| Data Transfer Objects | `CreateOrderRequest`, `CustomerResponse`, `OrderItemRequest`, `OrderResponse` |
| Entities/Models | `Customer`, `Order`, `OrderItem`, `OrderStatus` |
| Other | `BusinessException`, `NotFoundException` |

## Request flow

Which collaborators each endpoint's controller delegates to.

| Endpoint | Controller | Delegates to |
|---|---|---|
| `GET /api/customers/{id}` | `CustomerController` | `CustomerService` |
| `GET /api/orders` | `OrderController` | `OrderService` |
| `GET /api/orders/{id}` | `OrderController` | `OrderService` |
| `POST /api/orders` | `OrderController` | `OrderService` |
| `PATCH /api/orders/{id}/cancel` | `OrderController` | `OrderService` |
| `DELETE /api/orders/{id}` | `OrderController` | `OrderService` |
