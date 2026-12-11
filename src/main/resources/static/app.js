(function () {
    'use strict';

    angular.module('paymentsApp', [])
        .controller('PaymentsController', PaymentsController);

    PaymentsController.$inject = ['$http'];

    function PaymentsController($http) {
        var vm = this;

        vm.currencies = ['USD', 'EUR', 'GBP', 'INR'];
        vm.statuses = [null, 'PENDING', 'AUTHORIZED', 'SETTLED', 'REJECTED'];
        vm.statusFilter = null;
        vm.payments = [];
        vm.form = {currency: 'USD'};
        vm.error = null;
        vm.busy = false;

        vm.load = load;
        vm.create = create;
        vm.act = act;

        load();

        function load() {
            var params = vm.statusFilter ? {status: vm.statusFilter} : {};
            return $http.get('api/payments', {params: params})
                .then(function (res) { vm.payments = res.data.content; })
                .catch(showError);
        }

        function create() {
            vm.busy = true;
            vm.error = null;
            // A new key per submission; resubmitting the same request would reuse it
            var headers = {'Idempotency-Key': newKey()};
            $http.post('api/payments', vm.form, {headers: headers})
                .then(function () {
                    vm.form = {currency: vm.form.currency};
                    return load();
                })
                .catch(showError)
                .finally(function () { vm.busy = false; });
        }

        function act(payment, action) {
            vm.error = null;
            var body = action === 'reject' ? {reason: 'Rejected from dashboard'} : null;
            $http.post('api/payments/' + payment.reference + '/' + action, body)
                .then(load)
                .catch(showError);
        }

        function showError(res) {
            var d = res && res.data;
            vm.error = (d && (d.detail || d.title)) || ('Request failed with status ' + (res && res.status));
        }

        function newKey() {
            if (window.crypto && window.crypto.randomUUID) {
                return window.crypto.randomUUID();
            }
            return 'k-' + Date.now() + '-' + Math.random().toString(36).slice(2);
        }
    }
})();
