const path = require('path');

const { testPath } = expect.getState();
if (testPath.startsWith(path.join(__dirname, 'integration', path.sep))) {
  require('./integration/mongo');
}
