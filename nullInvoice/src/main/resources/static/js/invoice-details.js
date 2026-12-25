// Copyright (c) 2026 nullata
// Licensed under the Elastic License 2.0
// See the LICENSE file in the project root for details.
(function () {
    const snapshotFrame = document.getElementById('snapshotFrame');
    const snapshotStatus = document.getElementById('snapshotStatus');
    const snapshotTemplate = document.getElementById('invoiceHtmlSnapshot');
    const snapshotConfig = document.getElementById('snapshotConfig');
    if (!snapshotFrame || !snapshotStatus) {
        return;
    }

    const snapshotStatusLoaded = snapshotConfig && snapshotConfig.dataset.statusLoaded
            ? snapshotConfig.dataset.statusLoaded
            : 'Loaded';
    const snapshotStatusEmpty = snapshotConfig && snapshotConfig.dataset.statusEmpty
            ? snapshotConfig.dataset.statusEmpty
            : 'Empty';
    const snapshotEmptyHtml = snapshotConfig && snapshotConfig.dataset.emptyHtml
            ? snapshotConfig.dataset.emptyHtml
            : 'No HTML snapshot stored for this invoice.';

    function renderSnapshot() {
        if (!snapshotFrame) {
            return;
        }

        const html = snapshotTemplate ? snapshotTemplate.innerHTML.trim() : '';
        if (!html) {
            snapshotFrame.srcdoc = '<p style="padding:16px;font-family:system-ui;color:#64748b">' + snapshotEmptyHtml + '</p>';
            snapshotStatus.textContent = snapshotStatusEmpty;
            return;
        }

        snapshotFrame.srcdoc = html;
        snapshotStatus.textContent = snapshotStatusLoaded;
    }

    window.addEventListener('load', renderSnapshot);
})();

(function () {
    const modal = document.getElementById('markPaidModal');
    const openButton = document.getElementById('markPaidButton');
    if (!modal || !openButton) {
        return;
    }

    const form = document.getElementById('markPaidForm');
    const confirmButton = document.getElementById('markPaidConfirm');
    const cancelButton = document.getElementById('markPaidCancel');
    const commentField = document.getElementById('markPaidComment');

    function openModal() {
        modal.classList.remove('hidden');
        if (commentField) {
            commentField.focus();
        }
    }

    function closeModal() {
        modal.classList.add('hidden');
    }

    openButton.addEventListener('click', openModal);
    cancelButton.addEventListener('click', closeModal);

    // Close on overlay click (clicks on the dialog surface target the surface itself).
    modal.addEventListener('click', function (event) {
        if (event.target === modal) {
            closeModal();
        }
    });

    document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape' && !modal.classList.contains('hidden')) {
            closeModal();
        }
    });

    // Disable on submit (the submit event fires once per submission, even on double click).
    form.addEventListener('submit', function () {
        confirmButton.disabled = true;
    });

    // Re-enable when the browser restores the page from back/forward cache.
    window.addEventListener('pageshow', function () {
        confirmButton.disabled = false;
    });
})();
