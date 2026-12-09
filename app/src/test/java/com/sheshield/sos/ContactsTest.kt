package com.sheshield.sos

import com.sheshield.sos.core.Outcome
import com.sheshield.sos.data.local.ContactDao
import com.sheshield.sos.data.local.ContactEntity
import com.sheshield.sos.data.repository.RoomContactRepository
import com.sheshield.sos.ui.contacts.ContactsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** In-memory fake of the Room DAO - lets us test repository + ViewModel on the plain JVM. */
private class FakeContactDao : ContactDao {
    val table = MutableStateFlow<List<ContactEntity>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<ContactEntity>> = table
    override suspend fun getAll() = table.value
    override suspend fun insert(contact: ContactEntity): Long {
        check(table.value.none { it.phone == contact.phone }) { "UNIQUE constraint failed" }
        val withId = contact.copy(id = nextId++)
        table.value = table.value + withId
        return withId.id
    }
    override suspend fun countWithPhone(phone: String) = table.value.count { it.phone == phone }
    override suspend fun update(contact: ContactEntity) {
        table.value = table.value.map { if (it.id == contact.id) contact else it }
    }
    override suspend fun delete(contact: ContactEntity) {
        table.value = table.value.filterNot { it.id == contact.id }
    }
    override suspend fun setPrimary(id: Long) {
        table.value = table.value.map { it.copy(isPrimary = it.id == id) }
    }
    override suspend fun count() = table.value.size
}

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsTest {

    private lateinit var dao: FakeContactDao
    private lateinit var repo: RoomContactRepository

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher()) // viewModelScope uses Dispatchers.Main
        dao = FakeContactDao()
        repo = RoomContactRepository(dao)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `first contact becomes primary and number is normalised`() = runTest {
        val result = repo.add("Mom", "98765 43210", "Mother")
        assertTrue(result is Outcome.Success)
        val saved = dao.table.value.single()
        assertEquals("+919876543210", saved.phone)
        assertTrue(saved.isPrimary)
    }

    @Test fun `invalid phone is rejected`() = runTest {
        val result = repo.add("Mom", "12345", "")
        assertEquals("Enter a valid mobile number", (result as Outcome.Failure).reason)
        assertTrue(dao.table.value.isEmpty())
    }

    @Test fun `same number in another format is rejected as duplicate`() = runTest {
        repo.add("Mom", "9876543210", "")
        val result = repo.add("Mummy", "+91 98765-43210", "")
        assertTrue((result as Outcome.Failure).reason.contains("already"))
        assertEquals(1, dao.table.value.size)
    }

    @Test fun `blank name is rejected`() = runTest {
        assertTrue(repo.add(" ", "9876543210", "") is Outcome.Failure)
    }

    @Test fun `contact limit is enforced`() = runTest {
        repeat(RoomContactRepository.MAX_CONTACTS) { i -> repo.add("C$i", "98765432${"%02d".format(i)}", "") }
        val result = repo.add("Extra", "9123456789", "")
        assertTrue(result is Outcome.Failure)
    }

    @Test fun `viewmodel exposes message on success and failure`() = runTest {
        val vm = ContactsViewModel(repo)
        var closed = false
        vm.add("Sister", "9123456789", "") { closed = it }
        assertTrue(closed)
        assertEquals("Sister added", vm.message.value)

        vm.messageShown()
        vm.add("Bad", "000", "") { closed = it }
        assertEquals("Enter a valid mobile number", vm.message.value)
    }

    @Test fun `make primary moves the star`() = runTest {
        repo.add("A", "9000000001", "")
        repo.add("B", "9000000002", "")
        val b = dao.table.value.first { it.name == "B" }
        repo.makePrimary(b)
        assertEquals(listOf(false, true), dao.table.value.sortedBy { it.name }.map { it.isPrimary })
    }
}
