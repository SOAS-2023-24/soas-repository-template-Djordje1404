# Servisno orijentisana arhitektura sistema (SOAS) - Projektni zadatak

## Opis projekta
Ovaj projekat predstavlja mikroservisnu aplikaciju razvijenu u okviru predmeta **Servisno orijentisana arhitektura sistema**.  
Sistem omogućava upravljanje korisnicima, bankovnim računima, crypto novčanicima, razmenom fiat i crypto valuta, kao i međusobnu razmenu između fiat i crypto sredstava.

Aplikacija je realizovana kao skup nezavisnih mikroservisa koji međusobno komuniciraju putem REST poziva i registrovani su na **Eureka Naming Server**.  
Pristup svim servisima omogućen je preko **API Gateway** mikroservisa.

---

## Korišćene tehnologije
- Java
- Maven
- Spring Boot
- Spring Cloud Gateway
- Eureka Naming Server
- OpenFeign
- H2 in-memory baza podataka
- Docker

---

## Struktura projekta

### 1. Naming Server
Mikroservis koji predstavlja Eureka server.  
Svi ostali mikroservisi se registruju na ovaj server.

**Port:** `8761`

---

### 2. API Gateway
Mikroservis koji predstavlja ulaznu tačku aplikacije.  
Svi korisnički zahtevi se prosleđuju preko gateway-a.

Na nivou API Gateway-a implementirana je **Basic Authentication** autentifikacija.

**Port:** `8765`

---

### 3. Users Service
Mikroservis zadužen za upravljanje korisnicima sistema.

Za svakog korisnika se čuvaju:
- ID
- email
- password
- role

Podržane uloge:
- `OWNER`
- `ADMIN`
- `USER`

**Pravila pristupa:**
- `OWNER` može da dodaje, ažurira i briše sve korisnike
- `ADMIN` može da dodaje i ažurira korisnike sa rolom `USER`
- `USER` nema pristup ovom servisu

U sistemu može postojati samo jedan korisnik sa ulogom `OWNER`.

**Port:** `8770`

---

### 4. Bank Account
Mikroservis koji upravlja bankovnim računima korisnika.

Svaki bankovni račun sadrži:
- ID
- email korisnika
- stanje po fiat valutama

Podržane fiat valute:
- `EUR`
- `USD`
- `GBP`
- `CHF`
- `RSD`

**Pravila:**
- račun može imati samo korisnik sa rolom `USER`
- svaki korisnik može imati samo jedan račun
- pri kreiranju `USER` naloga automatski se kreira i bankovni račun
- pri brisanju `USER` naloga automatski se briše i njegov bankovni račun

**Pravila pristupa:**
- `OWNER` nema pristup ovom servisu
- `ADMIN` može da pregleda, dodaje i ažurira sve račune
- `USER` može da pregleda samo svoj račun

**Port:** `8200`

---

### 5. Crypto Wallet
Mikroservis koji upravlja crypto novčanicima korisnika.

Svaki wallet sadrži:
- ID
- email korisnika
- stanje po crypto valutama

Podržane crypto valute:
- `BTC`
- `ETH`
- `LTC`

**Pravila:**
- novčanik može imati samo korisnik sa rolom `USER`
- svaki korisnik može imati samo jedan novčanik
- pri kreiranju `USER` naloga automatski se kreira i crypto novčanik
- pri brisanju `USER` naloga automatski se briše i njegov crypto novčanik

**Pravila pristupa:**
- `OWNER` nema pristup ovom servisu
- `ADMIN` može da pregleda, dodaje i ažurira sve novčanike
- `USER` može da pregleda samo svoj novčanik

**Port:** `8300`

---

### 6. Currency Exchange
Mikroservis koji sadrži kurseve razmene fiat valuta.

Podržane fiat valute:
- `EUR`
- `USD`
- `GBP`
- `CHF`
- `RSD`

**Pravila pristupa:**
- svi korisnici mogu pristupiti ovom servisu

**Port:** `8000`

---

### 7. Currency Conversion
Mikroservis koji izvršava konverziju fiat valuta.

Prilikom zahteva:
- proverava stanje korisničkog bankovnog računa
- preuzima kurs iz `currency-exchange` servisa
- vrši razmenu valuta ako korisnik ima dovoljno sredstava
- vraća novo stanje i izveštaj o transakciji

**Pravila pristupa:**
- `OWNER` nema pristup
- `ADMIN` nema pristup
- `USER` može da koristi servis

U okviru ovog servisa implementirani su:
- **Circuit Breaker**
- **Chaos Monkey**

**Port:** `8100`

---

### 8. Crypto Exchange
Mikroservis koji sadrži kurseve razmene crypto valuta.

Podržane crypto valute:
- `BTC`
- `ETH`
- `LTC`

**Pravila pristupa:**
- svi korisnici mogu pristupiti ovom servisu

**Port:** `8400`

---

### 9. Crypto Conversion
Mikroservis koji izvršava konverziju crypto valuta.

Prilikom zahteva:
- proverava stanje korisničkog novčanika
- preuzima kurs iz `crypto-exchange` servisa
- vrši razmenu valuta ako korisnik ima dovoljno sredstava
- vraća novo stanje i izveštaj o transakciji

**Pravila pristupa:**
- `OWNER` nema pristup
- `ADMIN` nema pristup
- `USER` može da koristi servis

U okviru ovog servisa implementiran je:
- **Chaos Monkey**

**Port:** `8500`

---

### 10. Trade Service
Mikroservis koji omogućava trgovinu između fiat i crypto valuta.

Podržane funkcionalnosti:
- razmena fiat u crypto
- razmena crypto u fiat

Ako se koristi fiat valuta koja nije `USD` ili `EUR`, prvo se vrši odgovarajuća međukonverzija, pa zatim kupovina/prodaja crypto valute.

**Pravila pristupa:**
- `OWNER` nema pristup
- `ADMIN` nema pristup
- `USER` može da koristi servis

**Port:** `8600`

---

### 11. API modul
Sadrži:
- DTO klase
- deklaracije servisa
- Feign proxy interfejse

---

### 12. Util modul
Sadrži:
- prilagođene exception klase
- globalni exception handler
- standardizovane odgovore za greške

---

## Docker podrška
U projektu su kreirani:
- `Dockerfile` fajlovi za mikroservise
- `docker-compose.yaml`
- `.dockerignore`
- `.gitignore`

Takođe su Docker image-i postavljeni na Docker Hub nalog:

`djordje1404`

---

## Pokretanje aplikacije pomoću Docker-a
Iz root foldera projekta pokrenuti:
```bash
docker compose up --build
```
Za gašenje aplikacije pokrenuti:
```bash
docker compose down
```
---

## Portovi mikroservisa
* `8761` - Naming Server
* `8765` - API Gateway
* `8770` - Users Service
* `8200` - Bank Account
* `8300` - Crypto Wallet
* `8000` - Currency Exchange
* `8100` - Currency Conversion
* `8400` - Crypto Exchange
* `8500` - Crypto Conversion
* `8600` - Trade Service

---

## Test kredencijali
**OWNER**
* Email: `owner@uns.ac.rs`
* Password: `password`

**ADMIN**
* Email: `admin@uns.ac.rs`
* Password: `password`

**USER**
* Email: `user@uns.ac.rs`
* Password: `password`

Svi zahtevi preko API Gateway-a testiraju se pomoću **Basic Authentication** u Postman-u.

---

## Endpoint-i preko API Gateway-a
1. Users Service
  ```http
  GET    http://localhost:8765/users
  POST   http://localhost:8765/users/newUser
  PUT    http://localhost:8765/users/{id}
  DELETE http://localhost:8765/users/{id}
  ```
2. Bank Account
  ```http
  GET    http://localhost:8765/bank-accounts
GET    http://localhost:8765/bank-account/user
POST   http://localhost:8765/bank-accounts
PUT    http://localhost:8765/bank-accounts/{email}
DELETE http://localhost:8765/bank-accounts/{email}
  ```

3. Crypto Wallet
  ```http
  GET    http://localhost:8765/crypto-wallet
GET    http://localhost:8765/wallet/user
POST   http://localhost:8765/crypto-wallet
PUT    http://localhost:8765/crypto-wallet/{email}
DELETE http://localhost:8765/crypto-wallet/{email}
  ```

4. Currency Exchange
  ```http
  GET http://localhost:8765/currency-exchange?from=EUR&to=RSD
  ```

5. Currency Conversion
  ```http
  GET http://localhost:8765/currency-conversion?from=EUR&to=RSD&quantity=10
  ```

6. Crypto Exchange
  ```http
  GET http://localhost:8765/crypto-exchange?from=BTC&to=ETH
  ```

7. Crypto Conversion
  ```http
  GET http://localhost:8765/crypto-conversion?from=BTC&to=ETH&quantity=10
  ```

8. Trade Service
  ```http
  GET http://localhost:8765/trade-service?from=EUR&to=BTC&quantity=10
  ```
---

## H2 baza podataka
Za potrebe razvoja i testiranja koristi se H2 in-memory baza podataka.

Pošto je baza in-memory:
- podaci se resetuju nakon restarta aplikacije
- podaci se resetuju nakon gašenja Docker kontejnera

H2 Console je omogućena radi lakšeg testiranja i pregleda podataka tokom razvoja.

---

## Napomena
Projekat je uspešno testiran:
- pokretanjem iz STS okruženja
- pokretanjem kroz Docker okruženje

Svi mikroservisi se uspešno registruju na Eureka server i funkcionalnosti rade ispravno u oba slučaja.
