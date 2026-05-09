# Distributed BMP Zooming Platform — Dockerized Microservices Architecture

A distributed enterprise-grade platform for processing large BMP images using Docker containers, JMS messaging, Jakarta EE MDBs, Java RMI distributed computing, Node.js REST APIs, MySQL BLOB storage, MongoDB monitoring, and real-time front-end notifications.

The system demonstrates how modern microservice architectures can combine asynchronous messaging, distributed computation, and containerized deployment to efficiently process memory-intensive image operations such as zooming large BMP files.

---

# Overview

This project implements a complete distributed workflow for BMP image scaling and rendering.

A user uploads a large BMP picture from a web-based front-end and selects zoom parameters such as:

* Zoom In
* Zoom Out
* Percentage scaling (+/- %)

The request then travels through a network of six Docker containers where the image is asynchronously processed, distributed across multiple RMI computation nodes, persisted into databases, monitored through SNMP metrics, and finally returned to the user through a Node.js REST endpoint.

---

# System Architecture

## Containers

### C01 — Gateway Microservice

Java Javalin / Apache Tomcat 10

Responsibilities:

* REST API for image upload
* Receives BMP files from front-end
* JMS Topic Publisher
* WebSocket/REST notification service
* Job orchestration entry point

---

### C02 — Message Broker

Apache TomEE 10 + JMS Broker

Responsibilities:

* JMS Topics and Queues
* Binary message transport
* Asynchronous communication layer
* Decoupling between services

---

### C03 — Processing Coordinator

Apache TomEE 10

Responsibilities:

* Jakarta EE Message Driven Bean (MDB)
* JMS Topic Subscriber
* Java RMI Client
* Distributed image processing coordinator
* Final BMP reconstruction
* Database persistence trigger

---

### C04 — RMI Processing Node #1

Apache TomEE 10

Responsibilities:

* Java RMI Server
* BMP zoom algorithms
* Pixel interpolation
* Parallel image computation

---

### C05 — RMI Processing Node #2

Apache TomEE 10

Responsibilities:

* Java RMI Server
* Distributed bitmap processing
* Image segment transformation
* Computational workload balancing

---

### C06 — Storage & Monitoring Hub

Node.js + Express + MongoDB + MySQL

Responsibilities:

* REST API endpoints
* MySQL BLOB image storage
* MongoDB SNMP monitoring storage
* BMP rendering service
* Infrastructure monitoring APIs

---

# Workflow

## 1. Image Upload

The user uploads a BMP image from the front-end application using REST APIs.

---

## 2. JMS Publishing

C01 publishes the BMP image as a binary JMS message into the Topic hosted in C02.

---

## 3. MDB Consumption

C03 subscribes to the JMS Topic using a Jakarta EE Message Driven Bean (MDB).

---

## 4. Distributed Processing

C03 acts as an RMI client and delegates image processing tasks to:

* C04
* C05

Both RMI servers process image fragments in parallel.

---

## 5. Image Reconstruction

C03 receives processed BMP segments and reconstructs the final zoomed image.

---

## 6. Database Persistence

The final BMP image is stored inside MySQL as a BLOB object.

MongoDB simultaneously stores:

* CPU usage
* RAM usage
* Operating system information
* SNMP metrics from all nodes

---

## 7. Notification

Once processing is complete:

* C03 sends completion notification
* C01 informs the front-end via WebSocket or REST callback
* User receives a download link to the Node.js REST endpoint in C06

---

# Technologies Used

## Back-End

* Java 17+
* Jakarta EE
* Apache TomEE 10
* Javalin
* Apache Tomcat 10
* Java RMI
* JMS
* MDB (Message Driven Beans)

## Front-End

* JavaScript
* React / Angular / Vue.js
* HTML5
* CSS3

## Databases

* MySQL
* MongoDB

## Monitoring

* SNMP
* Node monitoring APIs

## Infrastructure

* Docker
* Docker Compose

---

# Features

* Distributed BMP image processing
* Parallel RMI computation
* Asynchronous JMS communication
* Real-time user notifications
* Binary image persistence
* Containerized microservices
* Infrastructure monitoring
* RESTful APIs
* WebSocket integration
* Scalable architecture

---

# Example Processing Flow

```text
Front-End
   |
   | REST Upload
   v
C01 - Gateway + JMS Publisher
   |
   | JMS Topic
   v
C02 - JMS Broker
   |
   | MDB Subscription
   v
C03 - Processing Coordinator
   |               |
   | RMI           | RMI
   v               v
C04             C05
   |               |
   +-------+-------+
           |
           v
C06 - Node.js + MySQL + MongoDB
           |
           v
Front-End Download Notification
```

---

# REST API Examples

## Upload BMP

```http
POST /api/upload
```

## Download Processed BMP

```http
GET /api/pictures/{id}
```

## View Monitoring Data

```http
GET /api/snmp/status
```

---

# Educational Value

This project demonstrates:

* Enterprise integration patterns
* Distributed systems design
* Message-oriented middleware
* Event-driven architectures
* Parallel processing
* Microservice orchestration
* Real-time communication
* Docker containerization
* Hybrid database architectures

It is ideal for:

* academic projects
* distributed systems courses
* enterprise Java demonstrations
* microservice architecture portfolios
* DevOps and containerization showcases

---

# Future Improvements

* Kubernetes orchestration
* Horizontal scaling of RMI workers
* RabbitMQ or Kafka integration
* Redis caching layer
* JWT authentication
* CI/CD pipelines
* Image compression optimization
* GPU accelerated processing
* Cloud-native deployment

---

# Author

Distributed BMP Zooming Platform
Enterprise Distributed Systems Project
Docker + Jakarta EE + JMS + RMI + Node.js + MongoDB + MySQL
