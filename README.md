## Getting Started

Make sure to see the Wiki for more information.

### Prerequisites

* Install **JDK 21.0.7**
```bash
sudo apt install openjdk-21-jdk
```
* Ensure **Gradle** is installed
```bash
sudo apt install gradle
```

### Build & Verify

After cloning the repository, run the following command in the project root directory to initialize the circomlib submodule, required to compile the circom-files:

```bash
git submodule update
```

When run the following in the project root directory to verify everything is working:

```bash
./gradlew check
```

---

### Basic Usage

Your entry point is the `Wallet` class.
Everything should be done using this class.
This is how you initialize a `Wallet` instance:
```kotlin
val myWallet = Wallet() { /* optional custom initialization */ }
```

In case you add custom initialization steps but still want to use parts of the default `Wallet` initialization,
you can call `defaultDependencyInit()` **at the beginning** of the init lambda.
This will register an `EDDSASignatureProvider`, a `SnarkJSService` as `ZKPProvider` as well as all the default services
for `ConsentCredential`, `DeviceSpecificationsCredential`, `PrequalificationCredential` and the `AggregatorPresentation`.

**Attention:** If you do not call  `defaultDependencyInit()` your custom initialization will be used *exclusively*
(and thus may be incomplete).

---

### Creating a Custom Credential

To add a custom credential type:

1. **Extend the `Credential` class** and implement all abstract methods.
    * Make sure to use `@Serialiable` to enable JSON parsing.
    * The `create` method **must not** access class variables.
    * The `members` function should return a list of class members.
        * **Order matters:** ensure members are returned in the correct sequence.
    * `toExtendedBigIntegerList()` can be implemented as you like, if you need additional (unhashed) data for proof generation.

   For examples on how to implement the create method you may refer to the existing credential types `ConsentCredential`,
   `DeviceSpecificationsCredential` and `PrequalificationCredential`.
```kotlin
@Serializable
class MyCredential(
    override val id: Uuid,
    override val issuer: PublicKey,
    override val holder: PublicKey,
    override val signature: Signature,
    override val timestamp: Timestamp,
    override val root: BigInteger,
    // your custom members go here
    val myCustomMember: String,
    // ...
) : Credential() {
    // make sure to exclude the extras from serialization
    @Transient
    override val extras: HashableCreationExtras<PoseidonHashable<out Any>> /* = ... */
    
    // ...
    
    override fun members(): List<KProperty1<MyCredential, Any>> = listOf(
        MyCredential::id,
        MyCredential::issuer,
        MyCredential::holder,
        MyCredential::signature,
        MyCredential::timestamp,
        MyCredential::root,
        MyCredential::myCustomMember,
        /* ... */
    )
    
    // ...
}
```

2. **Add dependencies** to enable persistence and management of credentials:
    * `GenericCredentialRepository`
    * `DeleteCredentialUseCase`
    * `StoreCredentialUseCase`
    * `GetCredentialUseCase`

   You may use the generic predefined services or implement your own.
3. **Register the credential for serialization**

```kotlin
val myWallet = Wallet() {
    defaultDependencyInit() // make sure to call this first if you don't initialize all services on your own
    // ...
    // add your custom credential types here
    // make sure the DB repository is registered as singleton
    single<GenericCredentialRepository<MyCredential>> { InMemoryGenericCredentialRepository<MyCredential>() }
    factory<DeleteCredentialUseCase<MyCredential>> { DeleteCredentialService(get<GenericCredentialRepository<MyCredential>>()) }
    factory<StoreCredentialUseCase<MyCredential>> { StoreCredentialService(get<GenericCredentialRepository<MyCredential>>()) }
    factory<GetCredentialUseCase<MyCredential>> { GetCredentialService(get<GenericCredentialRepository<MyCredential>>()) }
    
    // eventually, register the credential for serialization
    registerCredential(MyCredential::class)

    // ...
}
```

---

### Creating a Custom Presentation

To add a custom presentation type:

1. **Extend the `VerifiablePresentation` class** and implement all abstract methods.
    * Make sure to use `@Serialiable` to enable JSON parsing.
    * The `createCircuitInputs` method **must not** access class members.

   For examples on how to implement the methods you may refer to the existing presentation `AggregatorPresentation`.

2. **Define the proof circuit**:
    * Create a **Circom circuit** specific to your presentation.
    * Compile the circuit to generate the required artifacts using the `compile.sh` script.

3. **Add a presentation repository and register the presentation for serialization**

```kotlin
val myWallet = Wallet() {
    //...
    single<GenericPresentationRepository<MyPresentation>> { InMemoryGenericPresentationRepository<MyPresentation>() }
    registerPresentation(MyPresentation::class)
    //...
}
```